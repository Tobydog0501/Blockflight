package net.blockflight.client.record;

//? if <26.1 {
/*import com.mojang.blaze3d.buffers.GpuBuffer;
*///?}
import com.mojang.blaze3d.pipeline.RenderTarget;
//? if <26.1 {
/*import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
*///?}
import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.1 {
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
//?} else {
/*import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
*///?}
import java.nio.ByteBuffer;
//? if >=26.1 {
import java.util.Optional;
//?} else {
/*import java.util.OptionalInt;
*///?}
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Copies frames from the GPU without stalling: each frame is scaled into our own RGBA8 texture (the same
 * blit vanilla uses for Tracy frame capture), then copied into one of a few read-back buffers. The copy
 * finishes a frame or two later, when {@code RenderSystem.executePendingTasks()} runs our callback; the
 * callback maps the buffer and a worker thread reads the pixels out, so the render thread never touches them.
 * The mapping stays open until the worker is done and is closed again on the render thread ({@link #pump}).
 *
 * <p>All GPU API calls of the recorder live here (this is the only class that differs between game versions).
 * Render thread only, except where noted.
 */
final class FrameGrabber {
	private final int width;
	private final int height;
	private final GpuTexture texture;
	private final GpuTextureView view;
	private final GpuBuffer[] buffers;
	private final boolean[] busy;
	//? if >=26.1 {
	// Open mappings, null when the slot isn't being read.
	private final GpuBufferSlice.MappedView[] mapped;
	//?} else {
	/*// Open mappings, null when the slot isn't being read.
	private final GpuBuffer.MappedView[] mapped;
	*///?}
	/** Slots whose pixels the worker has finished reading; their mapping gets closed on the render thread. */
	private final ConcurrentLinkedQueue<Integer> readDone = new ConcurrentLinkedQueue<>();
	private final ExecutorService worker;
	private int inFlight;
	private int grabbed;
	/** Render-thread time spent in {@link #grab} and the fence callbacks, for the log line at the end. */
	private long renderNanos;
	private boolean closing;
	private boolean destroyed;

	FrameGrabber(int width, int height, int slots) {
		this.width = width;
		this.height = height;
		GpuDevice device = RenderSystem.getDevice();
		//? if >=26.1 {
		texture = device.createTexture("FPV recorder", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC, GpuFormat.RGBA8_UNORM,
		//?} else {
		/*texture = device.createTexture("FPV recorder", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC, TextureFormat.RGBA8,
		*///?}
			width, height, 1, 1);
		view = device.createTextureView(texture);
		buffers = new GpuBuffer[slots];
		busy = new boolean[slots];
		//? if >=26.1 {
		mapped = new GpuBufferSlice.MappedView[slots];
		//?} else {
		/*mapped = new GpuBuffer.MappedView[slots];
		*///?}
		for (int i = 0; i < slots; i++) {
			int n = i;
			// CLIENT_STORAGE: the CPU reads these, so the driver should keep them in (cached) system memory.
			buffers[i] = device.createBuffer(() -> "FPV recorder readback " + n,
				GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_HINT_CLIENT_STORAGE, (long) width * height * 4);
		}
		worker = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "FPV recorder readback");
			t.setDaemon(true);
			return t;
		});
	}

	/**
	 * Starts copying the current contents of {@code source}. {@code onReady} later receives the pixels on the
	 * worker thread, in grab order: RGBA, bottom row first, {@code width * height * 4} bytes, valid only during the call.
	 *
	 * @return false if every read-back buffer is still busy (the frame is skipped)
	 */
	boolean grab(RenderTarget source, Consumer<ByteBuffer> onReady) {
		long t0 = System.nanoTime();
		try {
			return grab0(source, onReady);
		} finally {
			renderNanos += System.nanoTime() - t0;
		}
	}

	private boolean grab0(RenderTarget source, Consumer<ByteBuffer> onReady) {
		pump();
		if (closing) return false;
		GpuTextureView src = source.getColorTextureView();
		if (src == null) return false;
		int slot = -1;
		for (int i = 0; i < buffers.length; i++) {
			if (!busy[i]) {
				slot = i;
				break;
			}
		}
		if (slot < 0) return false;

		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		//? if >=26.1 {
		try (RenderPass pass = encoder.createRenderPass(() -> "FPV recorder blit", view, Optional.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT));
			pass.setUniform("InSampler", src, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(3, 1, 0, 0);
		//?} else {
		/*try (RenderPass pass = encoder.createRenderPass(() -> "FPV recorder blit", view, OptionalInt.empty())) {
			pass.setPipeline(RenderPipelines.TRACY_BLIT);
			pass.bindTexture("InSampler", src, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(0, 3);
		*///?}
		}
		int s = slot;
		busy[s] = true;
		inFlight++;
		grabbed++;
		encoder.copyTextureToBuffer(texture, buffers[s], 0L, () -> copied(s, onReady), 0);
		return true;
	}

	/** Fence callback (render thread): the GPU copy has landed; map it and let the worker read it. */
	private void copied(int slot, Consumer<ByteBuffer> onReady) {
		long t0 = System.nanoTime();
		try {
			copied0(slot, onReady);
		} finally {
			renderNanos += System.nanoTime() - t0;
		}
	}

	private void copied0(int slot, Consumer<ByteBuffer> onReady) {
		if (closing) {
			release(slot);
			return;
		}
		ByteBuffer data;
		try {
			//? if >=26.1 {
			mapped[slot] = buffers[slot].map(true, false);
			//?} else {
			/*mapped[slot] = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffers[slot], true, false);
			*///?}
			data = mapped[slot].data();
		} catch (RuntimeException e) {
			Blockflight.LOGGER.warn("FPV recorder: could not read a frame back", e);
			release(slot);
			return;
		}
		worker.execute(() -> {
			try {
				onReady.accept(data);
			} catch (RuntimeException e) {
				Blockflight.LOGGER.warn("FPV recorder: could not read a frame back", e);
			} finally {
				readDone.add(slot);
			}
		});
	}

	/** Closes the mappings the worker is done with and frees their slots. Call every frame while this grabber exists. */
	void pump() {
		for (Integer slot; (slot = readDone.poll()) != null; ) {
			release(slot);
		}
	}

	private void release(int slot) {
		var m = mapped[slot];
		mapped[slot] = null;
		if (m != null) {
			try {
				m.close();
			} catch (RuntimeException e) {
				Blockflight.LOGGER.warn("FPV recorder: could not unmap a read-back buffer", e);
			}
		}
		busy[slot] = false;
		inFlight--;
		if (closing && inFlight == 0) destroy();
	}

	/** Frames copied or being read that haven't been handed back yet. */
	int inFlight() {
		return inFlight;
	}

	int grabbed() {
		return grabbed;
	}

	double renderMillisPerFrame() {
		return grabbed == 0 ? 0 : renderNanos / 1e6 / grabbed;
	}

	boolean isDestroyed() {
		return destroyed;
	}

	int width() {
		return width;
	}

	int height() {
		return height;
	}

	/** Stops grabbing; GPU objects are freed (by {@link #pump}) once the copies still in flight are done. */
	void close() {
		closing = true;
		pump();
		if (inFlight == 0) destroy();
	}

	/** Game is closing: waits briefly for the worker so nothing reads a buffer after it was freed. */
	void closeNow() {
		closing = true;
		worker.shutdown();
		try {
			worker.awaitTermination(1, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		pump();
		if (worker.isTerminated()) {
			// GPU copies that never landed don't matter anymore.
			inFlight = 0;
			destroy();
		}
	}

	private void destroy() {
		if (destroyed) return;
		destroyed = true;
		worker.shutdown();
		for (int i = 0; i < mapped.length; i++) {
			if (mapped[i] != null) {
				mapped[i].close();
				mapped[i] = null;
			}
		}
		view.close();
		texture.close();
		for (GpuBuffer b : buffers) b.close();
	}
}
