package net.blockflight.client.input;

//? if <26.1 {
/*import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;
import org.lwjgl.glfw.GLFW;

// Joysticks through GLFW (Minecraft before 26.1).
final class GlfwJoystickBackend implements JoystickBackend {
	private float[] axes = new float[0];
	private byte[] buttons = new byte[0];

	@Override
	public void scan(List<Device> out) {
		for (int jid = GLFW.GLFW_JOYSTICK_1; jid <= GLFW.GLFW_JOYSTICK_LAST; jid++) {
			if (GLFW.glfwJoystickPresent(jid)) {
				String name = GLFW.glfwGetJoystickName(jid);
				String guid = GLFW.glfwGetJoystickGUID(jid);
				out.add(new Device(jid, guid != null ? guid : "jid" + jid, name != null ? name : "Joystick " + (jid + 1)));
			}
		}
	}

	@Override
	public boolean read(Device d) {
		FloatBuffer fa = GLFW.glfwGetJoystickAxes(d.jid());
		ByteBuffer fb = GLFW.glfwGetJoystickButtons(d.jid());
		if (fa == null) {
			return false;
		}
		if (axes.length != fa.remaining()) axes = new float[fa.remaining()];
		fa.get(fa.position(), axes);
		if (fb != null) {
			if (buttons.length != fb.remaining()) buttons = new byte[fb.remaining()];
			fb.get(fb.position(), buttons);
		} else {
			buttons = new byte[0];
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

	@Override
	public void release() {
	}
}
*///?}
