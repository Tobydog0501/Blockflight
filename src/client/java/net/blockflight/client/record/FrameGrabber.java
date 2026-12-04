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
import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Copies frames from the GPU without stalling: each frame is scaled into our own RGBA8 texture (the same
 * blit vanilla uses for Tracy frame capture), then copied into one of a few read-back buffers. The copy
 * finishes a frame or two later, when {@code RenderSystem.executePendingTasks()} runs our callback.
 *
 * <p>All GPU API calls of the recorder live here (this is the only class that differs between game versions).
 * Render thread only.
 */
final class FrameGrabber {
	private final int width;
	private final int height;
	private final GpuTexture texture;
	private final GpuTextureView view;
	private final GpuBuffer[] buffers;
	private final boolean[] busy;
	private int inFlight;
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
		for (int i = 0; i < slots; i++) {
			int n = i;
			buffers[i] = device.createBuffer(() -> "FPV recorder readback " + n, GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
				(long) width * height * 4);
		}
	}

	/**
	 * Starts copying the current contents of {@code source}. {@code onReady} later receives the pixels:
	 * RGBA, bottom row first, {@code width * height * 4} bytes, valid only during the call.
	 *
	 * @return false if every read-back buffer is still busy (the frame is skipped)
	 */
	boolean grab(RenderTarget source, Consumer<ByteBuffer> onReady) {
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
		encoder.copyTextureToBuffer(texture, buffers[s], 0L, () -> done(s, onReady), 0);
		return true;
	}

	private void done(int slot, Consumer<ByteBuffer> onReady) {
		busy[slot] = false;
		inFlight--;
		try {
			if (!closing) {
				//? if >=26.1 {
				try (GpuBufferSlice.MappedView mapped = buffers[slot].map(true, false)) {
				//?} else {
				/*try (GpuBuffer.MappedView mapped = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffers[slot], true, false)) {
				*///?}
					onReady.accept(mapped.data());
				}
			}
		} catch (RuntimeException e) {
			Blockflight.LOGGER.warn("FPV recorder: could not read a frame back", e);
		} finally {
			if (closing && inFlight == 0) destroy();
		}
	}

	int inFlight() {
		return inFlight;
	}

	int width() {
		return width;
	}

	int height() {
		return height;
	}

	/** Stops grabbing; GPU objects are freed once the copies still in flight have landed. */
	void close() {
		closing = true;
		if (inFlight == 0) destroy();
	}

	private void destroy() {
		if (destroyed) return;
		destroyed = true;
		view.close();
		texture.close();
		for (GpuBuffer b : buffers) b.close();
	}
}
