package net.blockflight.client.record;

//? if <26.1 {
/*import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
*///?}
import com.mojang.blaze3d.pipeline.RenderTarget;
//? if <26.1 {
/*import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
*///?}
import com.mojang.blaze3d.systems.RenderSystem;
//? if <26.1 {
/*import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
*///?}
//? if >=26.1 {
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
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
import net.blockflight.video.PixelFormat;
//? if >=26.1 {
import net.minecraft.client.renderer.BindGroupLayouts;
//?}
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Copies frames from the GPU without stalling: each frame is drawn scaled into our own textures, then copied into
 * one of a few read-back buffers. The copy finishes a frame or two later, when {@code RenderSystem.executePendingTasks()}
 * runs our callback; the callback maps the buffer and a worker thread reads the pixels out, so the render thread never
 * touches them. The mapping stays open until the worker is done and is closed again on the render thread ({@link #pump}).
 *
 * <p>{@link PixelFormat#NV12} frames are converted by a shader (dvr_nv12.fsh) into a Y and a UV texture, already
 * top-down: 1.5 bytes per pixel instead of 4 to read back and pipe to the encoder, and nothing left for the CPU to
 * convert. {@link PixelFormat#RGBA} frames use vanilla's Tracy blit and come out bottom row first.
 *
 * <p>All GPU API calls of the recorder live here (this is the only class that differs between game versions).
 * Render thread only, except where noted.
 */
final class FrameGrabber {
	/** One texture we draw the frame into and copy out at {@code offset} in the read-back buffer. */
	private record Plane(GpuTexture texture, GpuTextureView view, RenderPipeline pipeline, long offset) {
	}

	private final int width;
	private final int height;
	private final PixelFormat format;
	private final Plane[] planes;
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

	/**
	 * @throws RuntimeException if the GPU objects can't be made, e.g. the NV12 shader doesn't compile on this driver
	 *     (nothing is left allocated then)
	 */
	FrameGrabber(int width, int height, int slots, PixelFormat format) {
		if (format == PixelFormat.NV12 && ((width | height) & 1) != 0) {
			throw new IllegalArgumentException("NV12 needs an even size, got " + width + "x" + height);
		}
		this.width = width;
		this.height = height;
		this.format = format;
		GpuDevice device = RenderSystem.getDevice();
		if (format == PixelFormat.NV12) {
			// Before allocating anything: these throw if the shader doesn't work here.
			Nv12.check(Nv12.LUMA);
			Nv12.check(Nv12.CHROMA);
			Plane luma = plane(device, "FPV recorder Y", width, height, true, Nv12.LUMA, 0);
			Plane chroma;
			try {
				chroma = plane(device, "FPV recorder UV", width, height / 2, true, Nv12.CHROMA, (long) width * height);
			} catch (RuntimeException e) {
				luma.view.close();
				luma.texture.close();
				throw e;
			}
			planes = new Plane[] {luma, chroma};
		} else {
			planes = new Plane[] {plane(device, "FPV recorder", width, height, false, RenderPipelines.TRACY_BLIT, 0)};
		}
		buffers = new GpuBuffer[slots];
		busy = new boolean[slots];
		//? if >=26.1 {
		mapped = new GpuBufferSlice.MappedView[slots];
		//?} else {
		/*mapped = new GpuBuffer.MappedView[slots];
		*///?}
		long size = format.frameBytes(width, height);
		for (int i = 0; i < slots; i++) {
			int n = i;
			// CLIENT_STORAGE: the CPU reads these, so the driver should keep them in (cached) system memory.
			buffers[i] = device.createBuffer(() -> "FPV recorder readback " + n,
				GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_HINT_CLIENT_STORAGE, size);
		}
		worker = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "FPV recorder readback");
			t.setDaemon(true);
			return t;
		});
	}

	private static Plane plane(GpuDevice device, String label, int w, int h, boolean oneByte, RenderPipeline pipeline, long offset) {
		int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC;
		//? if >=26.1 {
		GpuTexture texture = device.createTexture(label, usage, oneByte ? GpuFormat.R8_UNORM : GpuFormat.RGBA8_UNORM, w, h, 1, 1);
		//?} else {
		/*GpuTexture texture = device.createTexture(label, usage, oneByte ? TextureFormat.RED8 : TextureFormat.RGBA8, w, h, 1, 1);
		*///?}
		return new Plane(texture, device.createTextureView(texture), pipeline, offset);
	}

	/**
	 * Starts copying the current contents of {@code source}. {@code onReady} later receives the frame on the worker
	 * thread, in grab order, valid only during the call: {@link PixelFormat#frameBytes} bytes, NV12 top row first,
	 * RGBA bottom row first.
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
		for (Plane p : planes) {
			draw(encoder, p, src);
		}
		int s = slot;
		busy[s] = true;
		inFlight++;
		grabbed++;
		for (int i = 0; i < planes.length; i++) {
			// The GPU runs the copies in order, so the last one's fence covers them all.
			Runnable done = i == planes.length - 1 ? () -> copied(s, onReady) : () -> {
			};
			encoder.copyTextureToBuffer(planes[i].texture, buffers[s], planes[i].offset, done, 0);
		}
		return true;
	}

	/** Draws {@code src} scaled over the whole plane with the plane's pipeline. */
	private static void draw(CommandEncoder encoder, Plane plane, GpuTextureView src) {
		//? if >=26.1 {
		try (RenderPass pass = encoder.createRenderPass(() -> "FPV recorder blit", plane.view, Optional.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setPipeline(RenderSystem.getCompiledPipeline(plane.pipeline));
			pass.setUniform("InSampler", src, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(3, 1, 0, 0);
		}
		//?} else {
		/*try (RenderPass pass = encoder.createRenderPass(() -> "FPV recorder blit", plane.view, OptionalInt.empty())) {
			pass.setPipeline(plane.pipeline);
			pass.bindTexture("InSampler", src, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(0, 3);
		}
		*///?}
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

	PixelFormat format() {
		return format;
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
		for (Plane p : planes) {
			p.view.close();
			p.texture.close();
		}
		for (GpuBuffer b : buffers) b.close();
	}

	/** The two passes of the GPU NV12 conversion (built once; compiled on first use, again after resource reloads). */
	private static final class Nv12 {
		static final RenderPipeline LUMA = pipeline("dvr_nv12_luma", false);
		static final RenderPipeline CHROMA = pipeline("dvr_nv12_chroma", true);

		private static RenderPipeline pipeline(String name, boolean chroma) {
			//? if >=26.1 {
			RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(Blockflight.id("pipeline/" + name))
				.withVertexShader("core/screenquad")
				.withFragmentShader(Blockflight.id("core/dvr_nv12"))
				.withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.R8_UNORM, ColorTargetState.WRITE_ALL));
			//?} else {
			/*RenderPipeline.Builder b = RenderPipeline.builder()
				.withLocation(Blockflight.id("pipeline/" + name))
				.withVertexShader("core/screenquad")
				.withFragmentShader(Blockflight.id("core/dvr_nv12_legacy"))
				.withSampler("InSampler")
				.withDepthWrite(false)
				.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
				.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
			*///?}
			if (chroma) b.withShaderDefine("CHROMA");
			return b.build();
		}

		/** Compiles the pipeline now if needed; throws if this driver can't. */
		static void check(RenderPipeline pipeline) {
			//? if >=26.1 {
			RenderSystem.getCompiledPipeline(pipeline);
			//?} else {
			/*if (!RenderSystem.getDevice().precompilePipeline(pipeline).isValid()) {
				throw new IllegalStateException("shader " + pipeline.getLocation() + " did not compile");
			}
			*///?}
		}
	}
}
