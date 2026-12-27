package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;
import static net.blockflight.gametest.FpvClientGameTest.sticks;

import java.util.function.IntToDoubleFunction;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The motor sound of 0.10.0: which of a drone's four loops play and how high, idling, hovering and at full throttle, on board and from outside, and flying past.
 * With OpenAL's wave writer (ALSOFT_CONF, see docs/DEVELOPMENT.md) the sound can be measured afterwards: the test says when each part begins.
 */
final class MotorTest extends TestSite {
	private long start;

	private MotorTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(1700, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new MotorTest(ctx, world).run();
	}

	/** One of the loops, as {@link DroneSounds#motorLoops} has it: volume and pitch. */
	private record Loop(double volume, double pitch) {
	}

	/** The loop for low or high revs, heard from there, or null if it doesn't play. */
	private Loop loop(int drone, String which) {
		return ctx.computeOnClient(mc -> {
			for (String s : DroneSounds.motorLoops((DroneEntity) mc.level.getEntity(drone))) {
				if (s.startsWith(which + " ")) return new Loop(Double.parseDouble(s.split(" ")[2]), Double.parseDouble(s.split(" ")[3]));
			}
			return null;
		});
	}

	private int loops(int drone) {
		return ctx.computeOnClient(mc -> DroneSounds.motorLoops((DroneEntity) mc.level.getEntity(drone)).size());
	}

	private void at(String what) {
		say("motors, %.2f s: %s", (System.nanoTime() - start) / 1e9, what);
	}

	/** Holds the throttle, the drone hanging where it is. */
	private void throttle(float stick, Vec3 where, int ticks) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, stick, 0)));
		hang(where, ticks);
	}

	private void view(ClientConfig.CameraView view) {
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = view);
		ctx.waitTicks(8);
	}

	@Override
	void test() {
		start = System.nanoTime();
		onServer((level, player) -> player.getInventory().add(new ItemStack(ModItems.RADIO)));
		ctx.waitTicks(3);
		Vec3 up = at(0, 8, -8);
		world.getServer().computeOnServer(srv -> spawnDrone(srv, at(0, 0, -3), Frame.FIVE, true, null, null));
		ctx.waitTicks(10);
		gogglesOn();
		int drone = ctx.computeOnClient(mc -> FpvSession.get().drone().getId());
		assertTrue(loops(drone) == 0, "the motors are still off");

		// On board, as the pilot hears it.
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		takeOff(up);
		at("idling, on board");
		throttle(-1, up, 30);
		Loop idle = loop(drone, "low onboard");
		assertTrue(loops(drone) == 2 && idle != null && loop(drone, "high onboard").volume() == 0, "idling, only the low loop is heard, on board");
		at("half throttle, on board");
		throttle(-0.25F, up, 40);
		Loop low = loop(drone, "low onboard");
		at("full throttle, on board");
		throttle(1, up, 40);
		Loop full = loop(drone, "high onboard");
		assertTrue(loop(drone, "low onboard").volume() == 0 && full.volume() > low.volume() && full.pitch() > 1.55 && full.pitch() < 1.67,
			"at full throttle only the high loop is heard: " + full);
		assertTrue(low.pitch() > 1.15 * idle.pitch(), "more throttle is higher: " + idle + ", " + low);

		// The same from outside: with the camera behind it, and with the pilot's own eyes.
		view(ClientConfig.CameraView.CHASE);
		assertTrue(loops(drone) == 2 && loop(drone, "high outside") != null, "from behind it's heard from outside");
		at("full throttle, from behind");
		throttle(1, up, 30);
		view(ClientConfig.CameraView.FPV);
		assertTrue(loops(drone) == 2 && loop(drone, "high onboard") != null, "back in the FPV picture it's on board again");
		ctx.runOnClient(mc -> ClientConfig.get().hearing = ClientConfig.Hearing.PILOT);
		ctx.waitTicks(8);
		assertTrue(loops(drone) == 2 && loop(drone, "high outside") != null, "with the pilot's own ears it's outside");
		ctx.runOnClient(mc -> ClientConfig.get().hearing = ClientConfig.Hearing.DRONE);
		view(ClientConfig.CameraView.LINE_OF_SIGHT);
		assertTrue(loops(drone) == 2 && loop(drone, "high outside") != null, "in line of sight it's outside");

		Vec3 near = at(0, 2, -3.5);
		throttle(-1, near, 20);
		at("hovering 3 blocks away, line of sight");
		throttle(-0.35F, near, 60);
		at("full throttle 3 blocks away");
		throttle(1, near, 40);
		at("off the throttle");
		throttle(-0.35F, near, 30);
		// Past the pilot from the left to the right, 26 m/s.
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.1F, 0)));
		IntToDoubleFunction x = t -> -39 + 1.3 * t;
		hang(at(x.applyAsDouble(0), 3, -5), 15);
		at("flying past");
		double coming = 0;
		double going = 0;
		for (int t = 0; t < 60; t++) {
			hang(at(x.applyAsDouble(t), 3, -5), 1);
			if (t == 20) coming = loop(drone, "high outside").pitch();
			if (t == 45) going = loop(drone, "high outside").pitch();
		}
		assertTrue(coming > going * 1.1, "it's lower once it has gone past: " + coming + " -> " + going);
		at("end");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		hang(near, 3);
		gogglesOff();
		waitUntil("the motors stop when nobody flies it", 60, () -> loops(drone) == 0);
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		say("motor sound: idle x%.2f, half x%.2f, full x%.2f; flying past x%.2f -> x%.2f", idle.pitch(), low.pitch(), full.pitch(), coming, going);
		clean();
	}
}
