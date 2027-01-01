package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A clean site for the tests of one feature, with a stone floor and nothing above it, and short ways to do and see things there. */
abstract class TestSite {
	final ClientGameTestContext ctx;
	final TestSingleplayerContext world;
	/** Where the player stands, looking north. */
	final BlockPos feet;
	private double[] back = {};
	/** What was wrong so far, step by step. */
	private final java.util.List<String> wrong = new java.util.ArrayList<>();

	TestSite(ClientGameTestContext ctx, TestSingleplayerContext world, BlockPos feet) {
		this.ctx = ctx;
		this.world = world;
		this.feet = feet;
	}

	/** What's tested. */
	abstract void test();

	final void run() {
		back = server((level, player) -> new double[] {player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()});
		tp(feet, 180, 0);
		ctx.waitTicks(60);
		clean();
		tp(feet, 180, 0);
		ctx.waitTicks(20);
		test();
		tidy();
		command(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.1f %.1f", back[0], back[1], back[2], back[3], back[4]));
		ctx.waitTicks(40);
		assertTrue(wrong.isEmpty(), String.join(" | ", wrong));
	}

	/** Nothing of a step is left: no goggles, no screen, the settings as usual, an empty site. */
	private void tidy() {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(FpvClientGameTest.sticks(0, 0, -1, 0)));
		ctx.setScreen(() -> null);
		if (ctx.computeOnClient(mc -> FpvSession.get().active())) gogglesOff();
		ctx.runOnClient(mc -> {
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
		});
		onServer((level, player) -> player.getInventory().clearContent());
		clean();
	}

	/** One step of the test. With BLOCKFLIGHT_STEPS=name,name only those run. If something in it is wrong, the others still run, so that one run shows everything. */
	final void step(String name, Runnable what) {
		String only = System.getenv("BLOCKFLIGHT_STEPS");
		if (only != null && !only.isBlank() && !java.util.List.of(only.split(",")).contains(name)) return;
		long start = System.nanoTime();
		try {
			what.run();
			say("step %s: fine, %.0f s", name, (System.nanoTime() - start) / 1e9);
		} catch (RuntimeException | AssertionError e) {
			wrong.add(name + ": " + e.getMessage());
			say("step %s: WRONG: %s", name, e);
			e.printStackTrace();
			tidy();
			tp(feet, 180, 0);
			ctx.waitTicks(20);
		}
	}

	/** Everything off the site again: blocks, drones, items. */
	final void clean() {
		onServer((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			for (DroneEntity d : level.getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(200))) d.discard();
			setBox(level, feet.offset(-24, 0, -32), feet.offset(24, 20, 8), Blocks.AIR);
			setBox(level, feet.offset(-24, -1, -32), feet.offset(24, -1, 8), Blocks.STONE);
		});
		command("kill @e[type=item]");
	}

	final <T> T server(BiFunction<ServerLevel, ServerPlayer, T> what) {
		return world.getServer().computeOnServer(srv -> what.apply(srv.overworld(), srv.getPlayerList().getPlayers().get(0)));
	}

	final void onServer(BiConsumer<ServerLevel, ServerPlayer> what) {
		server((level, player) -> {
			what.accept(level, player);
			return null;
		});
	}

	final void command(String command) {
		world.getServer().runCommand(command);
	}

	final void tp(BlockPos to, double yaw, double pitch) {
		command(String.format(Locale.ROOT, "tp @a %.1f %d %.1f %.1f %.1f", to.getX() + 0.5, to.getY(), to.getZ() + 0.5, yaw, pitch));
	}

	final void put(BlockPos pos, Block block) {
		onServer((level, player) -> level.setBlock(pos, block.defaultBlockState(), 3));
	}

	final boolean is(BlockPos pos, Block block) {
		return server((level, player) -> level.getBlockState(pos).is(block));
	}

	final Vec3 at(double east, double up, double south) {
		return new Vec3(feet.getX() + 0.5 + east, feet.getY() + up, feet.getZ() + 0.5 + south);
	}

	/** Puts on the goggles for the drone the radio is linked to, or for the Freecam if that's chosen. */
	final void gogglesOn() {
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(3);
	}

	final void gogglesOff() {
		FpvClientGameTest.exitGoggles(ctx);
	}

	/** Takes off, hanging at a point. */
	final void takeOff(Vec3 where) {
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		hang(where, 2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "the drone should be flying, not " + warning());
	}

	final void hang(Vec3 where, int ticks) {
		FpvClientGameTest.hang(ctx, where.x, where.y, where.z, ticks);
	}

	/** Waits until something is so. How many ticks that took; fails after {@code most}. */
	final int waitUntil(String what, int most, BooleanSupplier done) {
		for (int i = 0; i <= most; i++) {
			if (done.getAsBoolean()) return i;
			ctx.waitTicks(1);
		}
		throw new AssertionError("within " + most + " ticks: " + what);
	}

	/** A mob that only stands there. */
	final UUID mob(EntityType<? extends Mob> type, Vec3 at) {
		return server((level, player) -> {
			Mob m = type.create(level, EntitySpawnReason.COMMAND);
			m.setPos(at);
			m.setPersistenceRequired();
			m.setNoAi(true);
			level.addFreshEntity(m);
			return m.getUUID();
		});
	}

	/** What stands above the hotbar. */
	final String overlay() {
		return ctx.computeOnClient(mc -> {
			//? if >=26.1 {
			Object of = mc.gui.hud;
			//?} else {
			/*Object of = mc.gui;
			*///?}
			return read(of, "overlayMessageString") instanceof net.minecraft.network.chat.Component c ? c.getString() : "";
		});
	}

	final void clearOverlay() {
		ctx.runOnClient(mc -> {
			//? if >=26.1 {
			mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
			//?} else {
			/*mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
			*///?}
		});
	}

	static Object read(Object of, String field) {
		for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
			try {
				java.lang.reflect.Field f = c.getDeclaredField(field);
				f.setAccessible(true);
				return f.get(of);
			} catch (NoSuchFieldException e) {
				// Then it's in the class above.
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no field " + field);
	}

	final boolean gone(UUID drone) {
		return server((level, player) -> level.getEntity(drone) == null);
	}

	final FpvSession.@org.jspecify.annotations.Nullable Warning warning() {
		return ctx.computeOnClient(mc -> FpvSession.get().warning());
	}

	final UUID flown() {
		return ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
	}

	static void say(String format, Object... args) {
		System.out.println("[blockflight-test] " + String.format(Locale.ROOT, format, args));
	}
}
