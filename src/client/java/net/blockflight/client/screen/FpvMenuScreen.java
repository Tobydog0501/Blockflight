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
import net.minecraft.client.gui.components.Tooltip;
import net.blockflight.client.config.ClientConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Hub for everything FPV: controller, bindings, profiles and physics. */
public class FpvMenuScreen extends FpvBaseScreen {
	public FpvMenuScreen(@Nullable Screen parent) {
		super(Component.translatable("screen.blockflight.menu"), parent);
	}

	/** Width of one menu column; the menu is two of them. */
	private static final int COLUMN = 130;
	/** Row spacing: seven rows fit above Done at a 240-pixel-high GUI. */
	private static final int ROW = 22;

	@Override
	protected void init() {
		int bw = COLUMN * 2 + 4;
		int x = width / 2 - bw / 2;
		int y = 50;
		var flyAs = addRenderableWidget(Gfx.<ClientConfig.DroneType>cycleButton(t -> Component.literal(t.displayName), ClientConfig.get().droneType)
			.withValues(java.util.List.of(ClientConfig.DroneType.values()))
			.create(x, y, bw, 20, Component.literal("Fly as"), (btn, t) -> {
				ClientConfig.get().droneType = t;
				ClientConfig.save();
			}));
		flyAs.setTooltip(Tooltip.create(Component.literal("Drone entity: a real drone in the world, which can crash, be shot and be seen by others. Freecam: a camera only, "
			+ "nothing in the world (mobs can't see or shoot it). Drones with a warhead or a dropper always fly as the entity.")));
		row(x, y += ROW, "Calibration", () -> new CalibrationScreen(this), "Switch Bindings", () -> new BindingsScreen(this));
		row(x, y += ROW, "Drone Profiles", () -> new ProfilesScreen(this), "Physics", () -> SettingsScreens.physics(this));
		row(x, y += ROW, "Rates & Throttle", () -> new RatesScreen(this), "Battery & Props", () -> SettingsScreens.battery(this));
		row(x, y += ROW, "Camera", () -> SettingsScreens.camera(this), "OSD", () -> new OsdSettingsScreen(this));
		row(x, y += ROW, "Video & Failsafe", () -> SettingsScreens.video(this), "Wind & Weather", () -> SettingsScreens.wind(this));
		row(x, y += ROW, "Recording (DVR)", () -> SettingsScreens.recording(this), "Server Rules", () -> new ServerRulesScreen(this));
		var notice = addRenderableWidget(CycleButton.onOffBuilder(ClientConfig.get().updateNotice)
			.create(x, height - 28, COLUMN, 20, Component.literal("Update notice"), (btn, on) -> {
				ClientConfig.get().updateNotice = on;
				if (on) ClientConfig.get().skippedUpdate = "";
				ClientConfig.save();
			}));
		notice.setTooltip(Tooltip.create(Component.literal("Tells you when a newer version of Blockflight is out. For that, the game asks GitHub at each start. "
			+ "Off and on again also brings back a version you didn't want to hear about.")));
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x + COLUMN + 4, height - 28, COLUMN, 20).build());
	}

	private void row(int x, int y, String left, java.util.function.Supplier<Screen> leftScreen, String right,
		java.util.function.Supplier<Screen> rightScreen) {
		addRenderableWidget(Button.builder(Component.literal(left), b -> Gfx.setScreen(leftScreen.get())).bounds(x, y, COLUMN, 20).build());
		addRenderableWidget(Button.builder(Component.literal(right), b -> Gfx.setScreen(rightScreen.get()))
			.bounds(x + COLUMN + 4, y, COLUMN, 20).build());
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
			int dx = COLUMN + 32;
			OsdRenderer.drawStick(g, width / 2 - dx, cy, v(cp, m.leftHorizontal, axes), v(cp, m.leftVertical, axes));
			OsdRenderer.drawStick(g, width / 2 + dx, cy, v(cp, m.rightHorizontal, axes), v(cp, m.rightVertical, axes));
		}
	}

	private static double v(ControllerProfile cp, Channel ch, float[] axes) {
		double x = cp.read(ch, axes);
		return ch == Channel.THROTTLE ? x * 2 - 1 : x;
	}
}
