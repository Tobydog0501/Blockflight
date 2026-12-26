package net.blockflight.client.record;

//? if >=1.21.11 {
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
import org.jspecify.annotations.Nullable;

/**
 * Copies frames from the GPU without stalling: each frame is drawn scaled into our own textures, then copied into
 * one of a few read-back buffers. The copy finishes a frame or a few later, when {@code RenderSystem.executePendingTasks()}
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
	/** Made when they're needed: the farther the GPU is behind, the more frames are on their way. */
	private final @Nullable GpuBuffer[] buffers;
	private final boolean[] busy;
	/** How many buffers there may be. */
	private int most;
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
	 * @param slots how many frames may be on their way at once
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
		most = slots;
		//? if >=26.1 {
		mapped = new GpuBufferSlice.MappedView[slots];
		//?} else {
		/*mapped = new GpuBuffer.MappedView[slots];
		*///?}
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
		int slot = 0;
		while (slot < most && busy[slot]) slot++;
		if (slot == most || !makeBuffer(slot)) return false;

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

	private boolean makeBuffer(int slot) {
		if (buffers[slot] != null) return true;
		try {
			// CLIENT_STORAGE: the CPU reads these, so the driver should keep them in (cached) system memory.
			buffers[slot] = RenderSystem.getDevice().createBuffer(() -> "FPV recorder readback " + slot,
				GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_HINT_CLIENT_STORAGE, format.frameBytes(width, height));
			return true;
		} catch (RuntimeException e) {
			Blockflight.LOGGER.warn("FPV recorder: no room for more than {} read-back buffers", slot, e);
			most = slot;
			return false;
		}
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
		for (GpuBuffer b : buffers) {
			if (b != null) b.close();
		}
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
//?} else {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferUploader;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.video.PixelFormat;
import net.minecraft.client.Minecraft;
import org.apache.commons.io.IOUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;

// Copies frames from the GPU without stalling (Minecraft 1.21.1, plain OpenGL; the newer versions use the game's GPU
// API). Each frame is drawn scaled into our own framebuffers, then read into one of a few pixel buffers
// (glReadPixels into a PBO returns at once). A fence per frame tells when the copy has landed; pump() checks the
// fences in grab order, maps the buffer, and a worker thread reads the pixels out. The mapping stays open until the
// worker is done and is closed again on the render thread (pump()).
//
// NV12 frames are converted by a shader (dvr_nv12_legacy.fsh) into a Y and a UV plane, already top-down. RGBA frames
// are a scaled blit and come out bottom row first. Every GL state changed here is read from GL first and put back with
// plain GL calls, never through GlStateManager: its caches (and the mods that hook them, e.g. Iris deferring blend
// and color mask changes) must keep describing the real state, or the game draws with wrong textures/blending after
// a recorded frame. Render thread only, except where noted.
final class FrameGrabber {
	// One framebuffer (with its texture) we draw the frame into and read out at offset in the pixel buffer.
	private record Plane(int texture, int framebuffer, int width, int height, int glFormat, long offset) {
	}

	// A frame whose copy is on its way: done when the fence is.
	private record Pending(int slot, long fence, Consumer<ByteBuffer> onReady) {
	}

	private static final String VERTEX = """
		#version 330
		out vec2 texCoord;
		void main() {
		    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
		    texCoord = uv;
		    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
		}
		""";

	private final int width;
	private final int height;
	private final PixelFormat format;
	private final long frameBytes;
	private final Plane[] planes;
	// NV12 only: the conversion program per plane, and an empty vertex array to draw with (0 for RGBA).
	private final int[] programs;
	private final int vertexArray;
	// Pixel buffers, made when they're needed (0: not yet): the farther the GPU is behind, the more frames are on their way.
	private final int[] buffers;
	private final boolean[] busy;
	// Slots whose pixel buffer is mapped (the worker is reading it).
	private final boolean[] mapped;
	private final ArrayDeque<Pending> pending = new ArrayDeque<>();
	// Slots whose pixels the worker has finished reading; they get unmapped on the render thread.
	private final ConcurrentLinkedQueue<Integer> readDone = new ConcurrentLinkedQueue<>();
	private final ExecutorService worker;
	// For glGetBooleanv(GL_COLOR_WRITEMASK).
	private final ByteBuffer colorMask = ByteBuffer.allocateDirect(16);
	private int inFlight;
	private int grabbed;
	// Render-thread time spent in grab and pump, for the log line at the end.
	private long renderNanos;
	private boolean closing;
	private boolean destroyed;

	// slots: how many frames may be on their way at once. Throws a RuntimeException if the GPU objects can't be made, e.g. the
	// NV12 shader doesn't compile on this driver (nothing is left allocated then).
	FrameGrabber(int width, int height, int slots, PixelFormat format) {
		if (format == PixelFormat.NV12 && ((width | height) & 1) != 0) {
			throw new IllegalArgumentException("NV12 needs an even size, got " + width + "x" + height);
		}
		this.width = width;
		this.height = height;
		this.format = format;
		this.frameBytes = format.frameBytes(width, height);
		if (format == PixelFormat.NV12) {
			// Before allocating anything else: these throw if the shader doesn't work here.
			String fragment = readShader();
			int luma = program(fragment, false);
			int chroma;
			try {
				chroma = program(fragment, true);
			} catch (RuntimeException e) {
				GL20.glDeleteProgram(luma);
				throw e;
			}
			programs = new int[] {luma, chroma};
			vertexArray = GL30.glGenVertexArrays();
			planes = new Plane[] {
				plane(width, height, GL30.GL_R8, GL11.GL_RED, 0),
				plane(width, height / 2, GL30.GL_R8, GL11.GL_RED, (long) width * height),
			};
		} else {
			programs = new int[0];
			vertexArray = 0;
			planes = new Plane[] {plane(width, height, GL11.GL_RGBA8, GL11.GL_RGBA, 0)};
		}
		buffers = new int[slots];
		busy = new boolean[slots];
		mapped = new boolean[slots];
		worker = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "FPV recorder readback");
			t.setDaemon(true);
			return t;
		});
	}

	private static String readShader() {
		try (Reader reader = Minecraft.getInstance().getResourceManager()
			.getResourceOrThrow(Blockflight.id("shaders/core/dvr_nv12_legacy.fsh")).openAsReader()) {
			return IOUtils.toString(reader);
		} catch (IOException e) {
			throw new IllegalStateException("could not read the NV12 shader", e);
		}
	}

	private static int program(String fragment, boolean chroma) {
		if (chroma) {
			int eol = fragment.indexOf('\n');
			fragment = fragment.substring(0, eol + 1) + "#define CHROMA\n" + fragment.substring(eol + 1);
		}
		int vs = shader(GL20.GL_VERTEX_SHADER, VERTEX);
		int fs;
		try {
			fs = shader(GL20.GL_FRAGMENT_SHADER, fragment);
		} catch (RuntimeException e) {
			GL20.glDeleteShader(vs);
			throw e;
		}
		int program = GL20.glCreateProgram();
		GL20.glAttachShader(program, vs);
		GL20.glAttachShader(program, fs);
		GL20.glLinkProgram(program);
		GL20.glDeleteShader(vs);
		GL20.glDeleteShader(fs);
		if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
			String log = GL20.glGetProgramInfoLog(program);
			GL20.glDeleteProgram(program);
			throw new IllegalStateException("NV12 shader did not link: " + log);
		}
		int prev = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		GL20.glUseProgram(program);
		GL20.glUniform1i(GL20.glGetUniformLocation(program, "InSampler"), 0);
		GL20.glUseProgram(prev);
		return program;
	}

	private static int shader(int type, String source) {
		int shader = GL20.glCreateShader(type);
		GL20.glShaderSource(shader, source);
		GL20.glCompileShader(shader);
		if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
			String log = GL20.glGetShaderInfoLog(shader);
			GL20.glDeleteShader(shader);
			throw new IllegalStateException("NV12 shader did not compile: " + log);
		}
		return shader;
	}

	private static Plane plane(int w, int h, int internalFormat, int glFormat, long offset) {
		int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, w, h, 0, glFormat, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
		int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		int framebuffer = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
		int status = GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
		if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
			GL30.glDeleteFramebuffers(framebuffer);
			GL11.glDeleteTextures(texture);
			throw new IllegalStateException("FPV recorder framebuffer incomplete: 0x" + Integer.toHexString(status));
		}
		return new Plane(texture, framebuffer, w, h, glFormat, offset);
	}

	// Starts copying the current contents of source. onReady later receives the frame on the worker thread, in grab
	// order, valid only during the call: PixelFormat.frameBytes bytes, NV12 top row first, RGBA bottom row first.
	// Returns false if every pixel buffer is still busy (the frame is skipped).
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
		int slot = 0;
		while (slot < buffers.length && busy[slot]) slot++;
		if (slot == buffers.length) return false;

		// Save what we change.
		int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		int prevPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		int packAlignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
		GL11.glDisable(GL11.GL_SCISSOR_TEST);

		if (format == PixelFormat.NV12) {
			drawPlanes(source);
		} else {
			Plane p = planes[0];
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.frameBufferId);
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, p.framebuffer);
			GL30.glBlitFramebuffer(0, 0, source.width, source.height, 0, 0, p.width, p.height,
				GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
		}

		// Read every plane into the slot's pixel buffer: returns at once, the GPU copies when it gets there.
		boolean made = buffers[slot] != 0;
		if (!made) buffers[slot] = GL15.glGenBuffers();
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[slot]);
		if (!made) GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, frameBytes, GL15.GL_STREAM_READ);
		GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
		for (Plane p : planes) {
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, p.framebuffer);
			GL11.glReadPixels(0, 0, p.width, p.height, p.glFormat, GL11.GL_UNSIGNED_BYTE, p.offset);
		}
		long fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);

		// Put it all back.
		GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, packAlignment);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, prevPack);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
		GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
		if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);

		busy[slot] = true;
		inFlight++;
		grabbed++;
		pending.add(new Pending(slot, fence, onReady));
		return true;
	}

	// NV12: draws source scaled over each plane with the plane's conversion program.
	private void drawPlanes(RenderTarget source) {
		boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
		GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
		int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		int prevVertexArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
		int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

		GL11.glDisable(GL11.GL_BLEND);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_STENCIL_TEST);
		GL11.glColorMask(true, true, true, true);
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		int prevSampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
		if (prevSampler != 0) GL33.glBindSampler(0, 0);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, source.getColorTextureId());
		// Scaled down with linear filtering, like the newer versions' sampler.
		int minFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
		int magFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL30.glBindVertexArray(vertexArray);
		for (int i = 0; i < planes.length; i++) {
			Plane p = planes[i];
			GL20.glUseProgram(programs[i]);
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, p.framebuffer);
			GL11.glViewport(0, 0, p.width, p.height);
			GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
		}

		GL30.glBindVertexArray(prevVertexArray);
		BufferUploader.invalidate();
		GL20.glUseProgram(prevProgram);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, magFilter);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
		if (prevSampler != 0) GL33.glBindSampler(0, prevSampler);
		GL13.glActiveTexture(prevActive);
		GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0, colorMask.get(2) != 0, colorMask.get(3) != 0);
		if (stencil) GL11.glEnable(GL11.GL_STENCIL_TEST);
		if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
		if (depth) GL11.glEnable(GL11.GL_DEPTH_TEST);
		if (blend) GL11.glEnable(GL11.GL_BLEND);
	}

	// Unmaps the buffers the worker is done with, and hands landed copies to the worker (in grab order). Call every
	// frame while this grabber exists.
	void pump() {
		long t0 = System.nanoTime();
		for (Integer slot; (slot = readDone.poll()) != null; ) {
			release(slot);
		}
		while (!pending.isEmpty()) {
			Pending p = pending.peek();
			int status = GL32.glClientWaitSync(p.fence, 0, 0);
			if (status == GL32.GL_TIMEOUT_EXPIRED) break;
			pending.poll();
			GL32.glDeleteSync(p.fence);
			if (status == GL32.GL_WAIT_FAILED) {
				Blockflight.LOGGER.warn("FPV recorder: could not read a frame back (fence wait failed)");
				release(p.slot);
			} else {
				copied(p.slot, p.onReady);
			}
		}
		renderNanos += System.nanoTime() - t0;
	}

	// The copy has landed: map it and let the worker read it.
	private void copied(int slot, Consumer<ByteBuffer> onReady) {
		if (closing) {
			release(slot);
			return;
		}
		int prevPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[slot]);
		ByteBuffer data = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0, frameBytes, GL30.GL_MAP_READ_BIT);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, prevPack);
		if (data == null) {
			Blockflight.LOGGER.warn("FPV recorder: could not read a frame back (map failed)");
			release(slot);
			return;
		}
		mapped[slot] = true;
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

	private void unmap(int slot) {
		if (!mapped[slot]) return;
		mapped[slot] = false;
		int prevPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[slot]);
		GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, prevPack);
	}

	private void release(int slot) {
		unmap(slot);
		busy[slot] = false;
		inFlight--;
		if (closing && inFlight == 0) destroy();
	}

	// Frames copied or being read that haven't been handed back yet.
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

	// Stops grabbing; GPU objects are freed (by pump) once the copies still in flight are done.
	void close() {
		closing = true;
		pump();
		if (inFlight == 0) destroy();
	}

	// Game is closing: waits briefly for the worker so nothing reads a buffer after it was freed.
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
		for (Pending p : pending) GL32.glDeleteSync(p.fence);
		pending.clear();
		for (int i = 0; i < buffers.length; i++) unmap(i);
		for (int b : buffers) GL15.glDeleteBuffers(b);
		for (Plane p : planes) {
			GL30.glDeleteFramebuffers(p.framebuffer);
			GL11.glDeleteTextures(p.texture);
		}
		for (int program : programs) GL20.glDeleteProgram(program);
		if (vertexArray != 0) GL30.glDeleteVertexArrays(vertexArray);
	}
}
*///?}
