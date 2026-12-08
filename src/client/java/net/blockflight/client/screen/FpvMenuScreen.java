package net.blockflight.client.screen;

import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.Device;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.StickMode;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.blockflight.client.config.ClientConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Hub for everything FPV: controller, bindings, profiles and physics. */
public class FpvMenuScreen extends FpvBaseScreen {
	public FpvMenuScreen(@Nullable Screen parent) {
		super(Component.translatable("screen.blockflight.menu"), parent);
	}

	@Override
	protected void init() {
		int bw = 200;
		int x = width / 2 - bw / 2;
		int y = 56;
		addRenderableWidget(CycleButton.<ClientConfig.DroneType>builder(t -> Component.literal(t.displayName), ClientConfig.get().droneType)
			.withValues(java.util.List.of(ClientConfig.DroneType.values()))
			.create(x, y, bw, 20, Component.literal("Drone type"), (btn, t) -> {
				ClientConfig.get().droneType = t;
				ClientConfig.save();
			}));
		addRenderableWidget(Button.builder(Component.literal("Controller Calibration"), b -> Gfx.setScreen(new CalibrationScreen(this))).bounds(x, y += 24, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Switch Bindings"), b -> Gfx.setScreen(new BindingsScreen(this))).bounds(x, y += 24, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Drone Profiles"), b -> Gfx.setScreen(new ProfilesScreen(this))).bounds(x, y += 24, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Physics"), b -> Gfx.setScreen(SettingsScreens.physics(this))).bounds(x, y += 24, bw / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Rates & Throttle"), b -> Gfx.setScreen(new RatesScreen(this))).bounds(x + bw / 2 + 2, y, bw / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Camera"), b -> Gfx.setScreen(SettingsScreens.camera(this))).bounds(x, y += 24, bw / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.literal("OSD"), b -> Gfx.setScreen(new OsdSettingsScreen(this))).bounds(x + bw / 2 + 2, y, bw / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Recording (DVR)"), b -> Gfx.setScreen(SettingsScreens.recording(this))).bounds(x, y += 24, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x, height - 28, bw, 20).build());
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		JoystickManager js = JoystickManager.get();
		Device d = js.active();
		ControllerProfile cp = js.profile();
		String status;
		int color;
		if (d == null) {
			status = "No controller found. Plug in your radio and choose \"USB Joystick (HID)\".";
			color = 0xFFFF7070;
		} else if (!js.isConnected()) {
			status = d.name() + ": disconnected";
			color = 0xFFFF7070;
		} else if (cp == null || !cp.isComplete()) {
			status = d.name() + ": not calibrated yet";
			color = 0xFFFFD060;
		} else {
			status = d.name() + ": ready (Mode " + cp.stickMode + ")";
			color = 0xFF70FF70;
		}
		Gfx.centered(g, font, status, width / 2, 24, color);
		Gfx.centered(g, font, "Profile: " + ProfileStore.active().name, width / 2, 38, 0xFFB0B0B0);

		if (cp != null && cp.isComplete() && js.isConnected()) {
			float[] axes = js.axes();
			StickMode m = cp.mode();
			int cy = 122;
			OsdRenderer.drawStick(g, width / 2 - 135, cy, v(cp, m.leftHorizontal, axes), v(cp, m.leftVertical, axes));
			OsdRenderer.drawStick(g, width / 2 + 135, cy, v(cp, m.rightHorizontal, axes), v(cp, m.rightVertical, axes));
		}
	}

	private static double v(ControllerProfile cp, Channel ch, float[] axes) {
		double x = cp.read(ch, axes);
		return ch == Channel.THROTTLE ? x * 2 - 1 : x;
	}
}
