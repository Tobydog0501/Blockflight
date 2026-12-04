package net.blockflight.client.input;

//? if >=26.1 {
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.List;
import net.blockflight.Blockflight;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLGUID;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLJoystick;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDL_GUID;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

// Joysticks through SDL3 (Minecraft 26.x). Minecraft only initializes SDL's video subsystem,
// so the joystick subsystem is started here on first use.
final class SdlJoystickBackend implements JoystickBackend {
	private boolean initTried;
	private boolean ready;
	private long handle;
	private int handleId = -1;
	private float[] axes = new float[0];
	private byte[] buttons = new byte[0];

	private void ensureInit() {
		if (initTried) return;
		initTried = true;
		try {
			SDLHints.SDL_SetHint(SDLHints.SDL_HINT_JOYSTICK_ALLOW_BACKGROUND_EVENTS, "1");
			if ((SDLInit.SDL_WasInit(SDLInit.SDL_INIT_JOYSTICK) & SDLInit.SDL_INIT_JOYSTICK) == 0
				&& !SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_JOYSTICK)) {
				Blockflight.LOGGER.error("Could not start SDL joystick support: {}", SDLError.SDL_GetError());
				return;
			}
			ready = true;
		} catch (Throwable t) {
			Blockflight.LOGGER.error("Could not start SDL joystick support", t);
		}
	}

	@Override
	public void scan(List<Device> out) {
		ensureInit();
		if (!ready) return;
		IntBuffer ids = SDLJoystick.SDL_GetJoysticks();
		if (ids == null) return;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			SDL_GUID guid = SDL_GUID.malloc(stack);
			ByteBuffer text = stack.malloc(33);
			for (int i = ids.position(); i < ids.limit(); i++) {
				int id = ids.get(i);
				String name = SDLJoystick.SDL_GetJoystickNameForID(id);
				SDLJoystick.SDL_GetJoystickGUIDForID(id, guid);
				SDLGUID.SDL_GUIDToString(guid, text);
				String g = MemoryUtil.memASCII(MemoryUtil.memAddress(text));
				out.add(new Device(id, g, name != null ? name : "Joystick " + (out.size() + 1)));
			}
		} finally {
			SDLStdinc.SDL_free(ids);
		}
	}

	@Override
	public boolean read(Device d) {
		ensureInit();
		if (!ready) return false;
		if (handle == 0 || handleId != d.jid()) {
			open(d.jid());
		}
		if (handle == 0 || !SDLJoystick.SDL_JoystickConnected(handle)) {
			return false;
		}
		SDLJoystick.SDL_UpdateJoysticks();
		int na = Math.max(0, SDLJoystick.SDL_GetNumJoystickAxes(handle));
		int nb = Math.max(0, SDLJoystick.SDL_GetNumJoystickButtons(handle));
		if (axes.length != na) axes = new float[na];
		if (buttons.length != nb) buttons = new byte[nb];
		for (int i = 0; i < na; i++) {
			axes[i] = Math.max(-1F, SDLJoystick.SDL_GetJoystickAxis(handle, i) / 32767F);
		}
		for (int i = 0; i < nb; i++) {
			buttons[i] = (byte) (SDLJoystick.SDL_GetJoystickButton(handle, i) ? 1 : 0);
		}
		return true;
	}

	@Override
	public float[] axes() {
		return axes;
	}

	@Override
	public byte[] buttons() {
		return buttons;
	}

	private void open(int id) {
		release();
		handle = SDLJoystick.SDL_OpenJoystick(id);
		handleId = handle != 0 ? id : -1;
		if (handle == 0) {
			Blockflight.LOGGER.warn("Could not open joystick {}: {}", id, SDLError.SDL_GetError());
		}
	}

	@Override
	public void release() {
		if (handle != 0) {
			SDLJoystick.SDL_CloseJoystick(handle);
		}
		handle = 0;
		handleId = -1;
	}
}
//?}
