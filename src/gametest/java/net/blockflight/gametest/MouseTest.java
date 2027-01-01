package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;
import static net.blockflight.gametest.FpvClientGameTest.sticks;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.ToDoubleFunction;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.screen.CalibrationScreen;
import net.blockflight.client.screen.SettingsScreens;
import net.blockflight.client.session.FpvSession;
import net.blockflight.osd.OsdElement;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Frame;
import net.blockflight.rc.SwitchBinding;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Flying with keyboard and mouse instead of a radio, by pressing the keys and moving the mouse. All angles are in degrees. */
final class MouseTest extends TestSite {
	private static final int SETTLE = 30;
	/** The same as the player's view turns by for one step of the mouse. */
	private double perStep;

	private MouseTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(3500, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new MouseTest(ctx, world).run();
	}

	@Override
	void test() {
		boolean overlay = ctx.computeOnClient(mc -> OsdStore.get().placement(OsdElement.STICKS).enabled);
		ctx.runOnClient(mc -> {
			OsdStore.get().placement(OsdElement.STICKS).enabled = false; // it shows by itself
			KeyMapping angle = Bindings.key(Action.ANGLE_MODE);
			assertTrue(angle.getDefaultKey().getValue() == InputConstants.KEY_M, "M is for angle mode");
			if (angle.isUnbound()) { // (options from before it had a key)
				angle.setKey(angle.getDefaultKey());
				KeyMapping.resetMapping();
			}
		});
		measure();
		step("turn", this::turn);
		step("sideways", this::sideways);
		step("acro", this::acro);
		step("screen", this::screen);
		step("rescue", this::rescue);
		step("settings", this::settings);
		step("radio", this::radio);
		ctx.runOnClient(mc -> OsdStore.get().placement(OsdElement.STICKS).enabled = overlay);
	}

	// ------------------------------------------------------------------ hands

	private double drone(ToDoubleFunction<DroneState> what) {
		return ctx.computeOnClient(mc -> what.applyAsDouble(FpvSession.get().state()));
	}

	/** Where its nose points, clockwise. */
	private double nose() {
		return drone(DroneState::yawDegrees);
	}

	/** Nose down. */
	private double tilt() {
		return drone(s -> Math.toDegrees(Math.asin(-s.forward(new Vector3d()).y)));
	}

	/** Right side down. */
	private double roll() {
		return drone(s -> Math.toDegrees(Math.asin(-s.rot.transform(new Vector3d(1, 0, 0)).y)));
	}

	private double lean() {
		return drone(s -> Math.toDegrees(Math.acos(Math.min(1, s.up(new Vector3d()).y))));
	}

	private double[] view() {
		return ctx.computeOnClient(mc -> new double[] {mc.player.getYRot(), mc.player.getXRot()});
	}

	private String mode() {
		return ctx.computeOnClient(mc -> FpvSession.get().modeName());
	}

	private static double between(double a, double b) {
		return (b - a) - 360 * Math.rint((b - a) / 360);
	}

	private static void near(double wanted, double got, double most, String what) {
		assertTrue(Math.abs(wanted - got) <= most, String.format(java.util.Locale.ROOT, "%s: %.1f, not %.1f", what, got, wanted));
	}

	/** Lets it fly on above the site, turning and tilting as it likes. */
	private void hover(int ticks) {
		Vec3 where = at(3, 8, -12);
		for (int i = 0; i < ticks; i++) {
			ctx.runOnClient(mc -> {
				DroneState s = FpvSession.get().state();
				s.pos.set(where.x, where.y, where.z);
				s.vel.zero();
			});
			ctx.waitTicks(1);
		}
	}

	/** Moves the mouse in ten small steps, as far as would turn the player's view by that much. */
	private void mouse(double right, double forward) {
		for (int i = 0; i < 10; i++) {
			ctx.getInput().moveCursor(right / perStep / 10, -forward / perStep / 10);
			if (ctx.computeOnClient(mc -> FpvSession.get().active() && FpvSession.get().state().armed)) hover(1);
			else ctx.waitTicks(1);
		}
	}

	private void measure() {
		theGameHasTheMouse();
		double before = view()[0];
		ctx.getInput().moveCursor(100, 0);
		ctx.waitTicks(2);
		perStep = between(before, view()[0]) / 100;
		say("one step of the mouse turns the view by %.3f degrees", perStep);
		assertTrue(perStep > 0.01, "without the goggles the mouse turns the view: " + perStep);
	}

	private void goggles(boolean radio) {
		for (int key : new int[] {InputConstants.KEY_A, InputConstants.KEY_D, InputConstants.KEY_UP}) ctx.getInput().releaseKey(key);
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		world.getServer().runOnServer(srv -> spawnDrone(srv, at(3, 0, -3), Frame.FIVE, true, null, null));
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(radio ? sticks(0, 0, -1, 0) : null));
		gogglesOn();
		if (!radio) ctx.getInput().holdKeyFor(InputConstants.KEY_S, 40); // the throttle stays where the last flight left it
		theGameHasTheMouse();
	}

	/** After a screen was open, the game ignores the first movement. */
	private void theGameHasTheMouse() {
		assertTrue(ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "the game should have the mouse");
		ctx.getInput().moveCursor(1, 0);
		ctx.waitTicks(1);
	}

	private void takeOff() {
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		ctx.getInput().holdKeyFor(InputConstants.KEY_W, 12);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "the drone should be flying, not " + warning());
		hover(SETTLE);
	}

	private void fly() {
		goggles(false);
		takeOff();
	}

	// ------------------------------------------------------------------ steps

	private void turn() {
		double[] eyes = view();
		goggles(false);
		assertTrue(mode().equals("ANGL"), "with the keyboard a flight starts in angle mode, not " + mode());
		double start = nose();
		mouse(50, 30);
		takeOff();
		near(0, between(start, nose()), 1, "before it's armed, the mouse doesn't turn it");
		near(0, lean(), 1, "nor tilt it: it takes off level");

		mouse(60, 0);
		hover(SETTLE);
		near(60, between(start, nose()), 1.5, "it turns as far as the view would");
		near(0, lean(), 1, "and stays level");
		mouse(-150, 0);
		hover(SETTLE);
		near(-90, between(start, nose()), 1.5, "and to the left");

		mouse(0, 25);
		hover(SETTLE);
		near(25, tilt(), 1.5, "pushed forward, the mouse tilts it forward");
		ctx.takeScreenshot("110-mouse-tilted");
		hover(60);
		near(25, tilt(), 1.5, "and it stays like that");
		near(-90, between(start, nose()), 1.5, "without turning");

		// Let go of, it flies to where its nose points.
		ctx.waitTicks(15);
		double[] v = ctx.computeOnClient(mc -> new double[] {FpvSession.get().state().vel.x, FpvSession.get().state().vel.z});
		double ahead = Math.toRadians(nose());
		double speed = -Math.sin(ahead) * v[0] + Math.cos(ahead) * v[1];
		assertTrue(speed > 1.5 && speed > 0.95 * Math.hypot(v[0], v[1]), "it flies ahead: " + speed + " of " + Math.hypot(v[0], v[1]) + " m/s");

		mouse(0, 400);
		hover(SETTLE);
		double most = ctx.computeOnClient(mc -> ProfileStore.active().maxAngle);
		near(most, tilt(), 1.5, "no further than the greatest angle");
		mouse(0, -15);
		hover(SETTLE);
		near(most - 15, tilt(), 1.5, "and back from there at once");

		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_MIDDLE);
		hover(3);
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_MIDDLE);
		hover(SETTLE);
		near(0, lean(), 1, "the mouse wheel levels it out");
		near(-90, between(start, nose()), 1.5, "with the nose where it was");

		double[] during = view();
		gogglesOff();
		ctx.waitTicks(5);
		double[] after = view();
		assertTrue(during[0] == eyes[0] && during[1] == eyes[1] && after[0] == eyes[0] && after[1] == eyes[1],
			"the player's own view hasn't moved: " + java.util.Arrays.toString(eyes) + java.util.Arrays.toString(during) + java.util.Arrays.toString(after));
		ctx.getInput().moveCursor(100, 0);
		ctx.waitTicks(2);
		near(100 * perStep, between(after[0], view()[0]), 0.1, "without the goggles the mouse turns the view again");
		clean();
	}

	private void sideways() {
		fly();
		double start = nose();
		double most = ctx.computeOnClient(mc -> ProfileStore.active().maxAngle);
		ctx.getInput().holdKey(InputConstants.KEY_D);
		hover(SETTLE);
		near(most, roll(), 1.5, "D tilts it to the right");
		near(0, between(start, nose()), 2, "without turning it");
		mouse(0, 400);
		hover(SETTLE);
		near(most, lean(), 2, "full forward and D together lean no more than the greatest angle");
		near(roll(), tilt(), 2, "both the same");
		ctx.takeScreenshot("111-mouse-forward-and-sideways");
		ctx.getInput().releaseKey(InputConstants.KEY_D);
		hover(SETTLE);
		near(0, roll(), 1.5, "without D it's only tilted forward");
		near(most, tilt(), 1.5, "as far as before");
		ctx.getInput().holdKey(InputConstants.KEY_A);
		hover(SETTLE);
		assertTrue(roll() < -most / 2, "A tilts it to the left: " + roll());
		ctx.getInput().releaseKey(InputConstants.KEY_A);
		gogglesOff();
		clean();
	}

	private void acro() {
		fly();
		mouse(0, 20);
		hover(SETTLE);
		double start = nose();
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		hover(5);
		assertTrue(mode().equals("ACRO"), "M switches to acro, not " + mode());
		mouse(60, 25);
		hover(SETTLE);
		near(0, between(start, nose()), 1, "there the mouse doesn't turn it");
		near(20, tilt(), 1.5, "nor tilt it");
		ctx.takeScreenshot("112-mouse-acro");
		ctx.getInput().holdKeyFor(InputConstants.KEY_D, 4);
		hover(10);
		assertTrue(between(start, nose()) > 15, "in acro D turns it: " + between(start, nose()));
		double turned = nose();
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		hover(SETTLE);
		assertTrue(mode().equals("ANGL"), "M switches back, not " + mode());
		near(0, lean(), 1, "level, whatever the mouse did meanwhile");
		near(0, between(turned, nose()), 6, "and its nose doesn't swing back to where the mouse pointed before");

		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		hover(3);
		assertTrue(mode().equals("ACRO"), "acro again, not " + mode());
		gogglesOff();
		clean();
		goggles(false);
		assertTrue(mode().equals("ANGL"), "the next flight starts in angle mode again, not " + mode());
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		ctx.waitTicks(2);
		gogglesOff();
		clean();
		goggles(true);
		assertTrue(mode().equals("ACRO"), "and one with a radio in acro, whatever the keyboard's pilot had, not " + mode());
		gogglesOff();
		clean();
	}

	private void screen() {
		fly();
		mouse(0, 20);
		ctx.getInput().holdKey(InputConstants.KEY_D);
		hover(SETTLE);
		double start = nose();
		assertTrue(roll() > 30, "D tilts it: " + roll());
		ctx.setScreen(() -> new Screen(Component.literal("The flight goes on")) {
			@Override
			public boolean isPauseScreen() {
				return false;
			}
		});
		mouse(60, 25);
		hover(SETTLE);
		near(0, roll(), 1.5, "with a screen open, D counts as let go of");
		near(20, tilt(), 1.5, "the mouse moves the pointer there, not the drone, which flies on as it was");
		near(0, between(start, nose()), 1.5, "and points where it did");
		ctx.getInput().releaseKey(InputConstants.KEY_D);
		ctx.setScreen(() -> null);
		theGameHasTheMouse();
		mouse(30, 0);
		hover(SETTLE);
		near(30, between(start, nose()), 1.5, "after that it's the drone that the mouse turns");
		gogglesOff();
		clean();
	}

	private void rescue() {
		fly();
		mouse(40, 20);
		hover(SETTLE);
		// (GPS Rescue has no key. Here it's on while the up arrow is held.)
		ctx.runOnClient(mc -> JoystickManager.get().profile().bindings.put(Action.GPS_RESCUE.name(), SwitchBinding.axis(1, 0.9, 1.01)));
		ctx.getInput().holdKey(InputConstants.KEY_UP);
		hover(20);
		assertTrue(mode().equals("RESCUE"), "the rescue should fly, not " + mode());
		double start = nose();
		mouse(60, 30);
		hover(10);
		near(0, between(start, nose()), 2, "the mouse doesn't turn it then");
		ctx.getInput().releaseKey(InputConstants.KEY_UP);
		hover(3);
		ctx.runOnClient(mc -> JoystickManager.get().profile().bindings.remove(Action.GPS_RESCUE.name()));
		hover(SETTLE);
		assertTrue(mode().equals("ANGL"), "then the pilot flies again, not " + mode());
		near(0, lean(), 1, "from level, not from where the mouse had it before the rescue");
		near(0, between(start, nose()), 2, "with the nose where the rescue left it");
		gogglesOff();
		clean();
	}

	private void settings() {
		fly();
		double start = nose();
		ctx.runOnClient(mc -> {
			ClientConfig.get().mouseSensitivity = 0.5;
			ClientConfig.get().mouseInverted = true;
		});
		mouse(60, 30);
		hover(SETTLE);
		ctx.runOnClient(mc -> {
			ClientConfig.get().mouseSensitivity = 1;
			ClientConfig.get().mouseInverted = false;
		});
		near(30, between(start, nose()), 1.5, "half the sensitivity turns it half as far");
		near(-15, tilt(), 1.5, "and inverted, pushing forward tilts it back");
		gogglesOff();
		clean();

		ctx.setScreen(() -> SettingsScreens.physics(null));
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> net.blockflight.client.render.Gfx.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0 - 90, 100, 0, -50));
		ctx.waitTicks(2);
		ctx.takeScreenshot("113-mouse-settings");
		ctx.runOnClient(mc -> {
			Screens.button(net.blockflight.client.render.Gfx.screen(), "Mouse sensitivity: 100%");
			Screens.button(net.blockflight.client.render.Gfx.screen(), "Invert mouse tilt");
		});
		ctx.setScreen(() -> new CalibrationScreen(null));
		ctx.waitTicks(2);
		ctx.takeScreenshot("114-mouse-calibration");
		ctx.runOnClient(mc -> Screens.button(net.blockflight.client.render.Gfx.screen(), "> Keyboard + mouse"));
		ctx.setScreen(() -> null);
	}

	/** Whoever flies with a radio doesn't notice any of it. */
	private void radio() {
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE)); // without the goggles M may be for a map
		ctx.waitTicks(3);
		goggles(true);
		assertTrue(mode().equals("ACRO"), "with a radio there's no angle mode until somebody wants it, not " + mode());
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().withMouse()), "and no mouse");
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.1f, 0)));
		hover(SETTLE);
		assertTrue(mode().equals("ANGL"), "here the key switches angle mode on, not " + mode());
		double start = nose();
		mouse(60, 30);
		hover(SETTLE);
		near(0, between(start, nose()), 0.5, "the mouse doesn't turn it");
		near(0, lean(), 0.5, "nor tilt it");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0.5f, 0.1f, 0)));
		hover(SETTLE);
		near(ctx.computeOnClient(mc -> ProfileStore.active().maxAngle) / 2, tilt(), 1.5, "the radio does");
		ctx.getInput().pressKey(Bindings.key(Action.ANGLE_MODE));
		ctx.waitTicks(2);
		assertTrue(mode().equals("ACRO"), "and off again, not " + mode());
		gogglesOff();
		clean();
	}
}
