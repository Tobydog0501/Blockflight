package net.blockflight.video;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Turns a stream of raw frames into a constant-frame-rate video file, off the render thread.
 *
 * <p>Each frame is tagged with the frame slot it starts at (slot = seconds * fps). A frame lasts until
 * the next frame's slot, so slots that had no frame (game FPS below the video FPS, or a dropped frame)
 * repeat the previous image. Frames are top-down, in the {@link PixelFormat} the encoder was made for (RGBA unless
 * it says otherwise); the buffer is handed back through {@code recycle} once the encoder no longer needs it.
 *
 * @param <T> the per-frame data after {@link #prepare} (e.g. a JPEG), written in order by one thread
 */
public abstract class VideoEncoder<T> {
	private record Item<T>(@Nullable CompletableFuture<T> data, long slot) {
	}

	public final int width;
	public final int height;
	public final int fps;
	public final Path file;
	protected final Consumer<byte[]> recycle;
	private final ArrayBlockingQueue<Item<T>> queue;
	private final @Nullable ExecutorService pool;
	private final Thread writer;
	private volatile @Nullable Throwable error;
	private volatile boolean closing;
	private volatile long frames;
	private volatile long lengthSlots;

	protected VideoEncoder(int width, int height, int fps, Path file, Consumer<byte[]> recycle, int maxQueued, @Nullable ExecutorService pool) {
		this.width = width;
		this.height = height;
		this.fps = fps;
		this.file = file;
		this.recycle = recycle;
		this.queue = new ArrayBlockingQueue<>(Math.max(2, maxQueued));
		this.pool = pool;
		this.writer = new Thread(this::run, "FPV recorder writer");
		this.writer.setDaemon(true);
		this.writer.setPriority(Thread.NORM_PRIORITY - 1);
	}

	/** Starts the writer thread. Call at the end of a subclass constructor. */
	protected final void start() {
		writer.start();
	}

	/** Turns a raw frame into what {@link #write} needs. Must eventually {@link #recycle} the frame. May run on pool threads. */
	protected abstract T prepare(byte[] rgba) throws Exception;

	/** Writes one prepared frame shown for {@code slots} frame slots. Called in order on the writer thread. */
	protected abstract void write(T data, int slots) throws IOException;

	/** Releases a prepared frame after it was written (or skipped after an error). */
	protected void release(T data) {
	}

	/** Finalizes the file. Called once on the writer thread, also after errors. */
	protected abstract void finish() throws IOException;

	/**
	 * Queues a frame starting at the given slot. Returns false (and does not take the buffer) when the encoder
	 * is behind, failed or closing; the caller then keeps/recycles the buffer and the previous frame lasts longer.
	 */
	public boolean offer(byte[] rgba, long slot) {
		if (closing || error != null || queue.remainingCapacity() == 0) {
			return false;
		}
		CompletableFuture<T> data;
		if (pool == null) {
			try {
				data = CompletableFuture.completedFuture(prepare(rgba));
			} catch (Throwable t) {
				fail(t);
				return false;
			}
		} else {
			data = CompletableFuture.supplyAsync(() -> {
				try {
					return prepare(rgba);
				} catch (RuntimeException e) {
					throw e;
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			}, pool);
		}
		if (!queue.offer(new Item<>(data, slot))) {
			data.thenAccept(this::release);
			return true; // buffer is owned by prepare() now
		}
		return true;
	}

	/**
	 * Finishes the video: the last frame lasts until {@code endSlot}. Blocks up to {@code timeoutMs} for the
	 * writer to finish. Returns false if it did not finish in time (it keeps going in the background).
	 */
	public boolean close(long endSlot, long timeoutMs) {
		if (closing) {
			return join(timeoutMs);
		}
		closing = true;
		long deadline = System.currentTimeMillis() + timeoutMs;
		try {
			if (!queue.offer(new Item<>(null, endSlot), Math.max(1, timeoutMs), TimeUnit.MILLISECONDS)) {
				fail(new IOException("Encoder did not accept end of stream in time"));
				writer.interrupt();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return join(Math.max(1, deadline - System.currentTimeMillis()));
	}

	private boolean join(long timeoutMs) {
		try {
			writer.join(timeoutMs);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return !writer.isAlive();
	}

	public @Nullable Throwable error() {
		return error;
	}

	public boolean isFinished() {
		return closing && !writer.isAlive();
	}

	/** Frames written so far (each stored image counts once). */
	public long frames() {
		return frames;
	}

	/** Video length written so far, in frame slots. */
	public long lengthSlots() {
		return lengthSlots;
	}

	public int queued() {
		return queue.size();
	}

	protected final void fail(Throwable t) {
		if (error == null) {
			error = t;
		}
	}

	/** Longest a single frame may be stretched; keeps a frozen game (minimized window) from writing minutes of one frame. */
	protected int maxStretch() {
		return fps * 2;
	}

	private void run() {
		T pending = null;
		long pendingSlot = 0;
		try {
			while (true) {
				Item<T> item = queue.take();
				if (item.data() == null) {
					if (pending != null) {
						emit(pending, item.slot() - pendingSlot);
						pending = null;
					}
					break;
				}
				T data = item.data().join();
				if (pending != null) {
					T p = pending;
					pending = null;
					emit(p, item.slot() - pendingSlot);
				}
				pending = data;
				pendingSlot = item.slot();
			}
		} catch (Throwable t) {
			fail(t);
			if (pending != null) release(pending);
			for (Item<T> rest; (rest = queue.poll()) != null; ) {
				if (rest.data() != null) rest.data().thenAccept(this::release);
			}
		} finally {
			try {
				finish();
			} catch (Throwable t) {
				fail(t);
			}
			if (pool != null) pool.shutdownNow();
		}
	}

	private void emit(T data, long gap) throws IOException {
		int slots = (int) Math.max(1, Math.min(gap, maxStretch()));
		try {
			write(data, slots);
		} finally {
			release(data);
		}
		frames++;
		lengthSlots += slots;
	}
}
