package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads;
import net.blockflight.network.Net;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModItems;
import net.blockflight.server.TrackedByPilots;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A drone far from its pilot: they keep it and see what's around it, they hear of it when it's lost, and meanwhile their body stays a body, and a player who isn't idle. All flights go east. */
final class FarFlightTest extends TestSite {
	/** Chunks: the drone may fly 176 blocks then. */
	private static final int RENDER_DISTANCE = 12;
	/** Blocks from the pilot. More than the 128 that Minecraft sends monsters over, and that it sends a drone over with Entity Distance at 50 %. */
	private static final double FAR = 140;
	private static final double UP = 8;

	private FarFlightTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2900, 0, 1500));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FarFlightTest(ctx, world).run();
	}

	@Override
	void test() {
		int renderDistance = ctx.computeOnClient(mc -> mc.options.renderDistance().get());
		double entityDistance = ctx.computeOnClient(mc -> mc.options.entityDistanceScaling().get());
		renderDistance(RENDER_DISTANCE);
		BlockPos there = feet.offset((int) FAR + 16, 0, 0);
		ctx.waitFor(mc -> mc.level.getChunkSource().hasChunk(there.getX() >> 4, there.getZ() >> 4), 600);
		step("reach", () -> reach(entityDistance));
		step("mobs", this::mobs);
		step("hit", this::hit);
		step("vanished", this::vanished);
		step("never-there", this::neverThere);
		step("idle", this::idle);
		step("body", this::body);
		step("keys", this::keys);
		step("cost", this::cost);
		renderDistance(renderDistance);
	}

	// ------------------------------------------------------------------ helpers

	private void renderDistance(int chunks) {
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(chunks);
			mc.options.broadcastOptions(); // (the server sends no more than the player has asked for)
		});
	}

	private UUID drone(Warhead warhead) {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(3, 0, 0), Frame.FIVE, true, warhead, null));
		ctx.waitTicks(10);
		return id;
	}

	private UUID husk(Vec3 where) {
		//? if >=26.1 {
		EntityType<? extends Mob> type = net.minecraft.world.entity.EntityTypes.HUSK;
		//?} else {
		/*EntityType<? extends Mob> type = EntityType.HUSK;
		*///?}
		UUID id = mob(type, where);
		onServer((level, player) -> level.getEntity(id).setNoGravity(true));
		return id;
	}

	/** Whether the player's game knows this one. */
	private boolean known(UUID id) {
		return ctx.computeOnClient(mc -> {
			for (Entity e : mc.level.entitiesForRendering()) if (e.getUUID().equals(id)) return true;
			return false;
		});
	}

	/** Out there, 80 m/s. Whether something was so all the way. */
	private boolean flyOut(BooleanSupplier always) {
		boolean so = true;
		for (double east = 4; east <= FAR; east += 4) {
			hang(at(east, UP, 0), 1);
			so &= always.getAsBoolean();
		}
		hang(at(FAR, UP, 0), 20);
		return so;
	}

	private boolean flying() {
		return ctx.computeOnClient(mc -> FpvSession.get().active());
	}

	private <T> T body(java.util.function.Function<ServerPlayer, T> what) {
		return server((level, player) -> what.apply(player));
	}

	private boolean piloted(UUID drone) {
		return server((level, player) -> ((DroneEntity) level.getEntity(drone)).getPilot() != null);
	}

	// ------------------------------------------------------------------ tests

	/** Minecraft sends entities as far as the player's Entity Distance says, counted from their body. The drone may go on as far as the radio reaches. */
	private void reach(double usual) {
		ctx.runOnClient(mc -> mc.options.entityDistanceScaling().set(0.5));
		try {
			UUID id = drone(null);
			gogglesOn();
			takeOff(at(4, UP, 0));
			flyOut(() -> true);
			assertTrue(flying() && known(id), "with Entity Distance at 50 % the flight goes on " + FAR + " blocks away: flying " + flying() + ", drone there " + known(id));
			hang(at(FAR, UP, 0), 40);
			assertTrue(flying(), "and it stays so");
			gogglesOff();
			assertTrue(!piloted(id), "then the drone is let go");
			// And back in, from the same place: it's far away, and lies on the ground by now or falls.
			gogglesOn();
			assertTrue(flying(), "the goggles find it again out there");
			gogglesOff();
		} finally {
			ctx.runOnClient(mc -> mc.options.entityDistanceScaling().set(usual));
		}
	}

	private void mobs() {
		UUID there = husk(at(FAR + 10, UP, 2)), here = husk(at(6, 0, -4));
		UUID id = drone(null);
		ctx.waitTicks(20);
		assertTrue(!known(there) && known(here), "from the ground the player only has the near one: far " + known(there) + ", near " + known(here));
		gogglesOn();
		takeOff(at(4, UP, 0));
		boolean always = flyOut(() -> known(here));
		assertTrue(known(there), "the pilot sees the mob ten blocks in front of the drone, 150 from their body");
		ctx.takeScreenshot("97-mob-far-away");
		assertTrue(always && known(here), "and never loses the one beside their body");
		gogglesOff();
		waitUntil("without the goggles it's too far away again", 20, () -> !known(there));
		assertTrue(known(here), "the near one stays");
		// As the drone does, which is within its own range: it has 512 blocks, as players have.
		assertTrue(known(id), "the drone is still seen from here");
	}

	/** An impact fuse goes off at mobs, too. For that the pilot's game has to know them. */
	private void hit() {
		UUID target = husk(at(FAR + 10, UP, 0));
		drone(Warhead.of(WarheadType.HE, 2));
		gogglesOn();
		takeOff(at(4, UP, 0));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(2);
		flyOut(() -> true);
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.resetAt(at(FAR + 6, 0, 0).x, at(0, UP + 1.2, 0).y, at(0, 0, 0).z, -90);
			st.vel.set(18, 0, 0);
		});
		waitUntil("the kamikaze goes off at the mob", 30, () -> !flying());
		ctx.waitTicks(10);
		String left = server((level, player) -> level.getEntity(target) instanceof LivingEntity m && m.isAlive() ? "health " + m.getHealth() : "dead");
		assertTrue(left.equals("dead"), "2 TNT at arm's length: " + left);
	}

	/** Something went wrong and the pilot's game has lost the drone, without a word from the server. */
	private void vanished() {
		UUID id = drone(null);
		gogglesOn();
		takeOff(at(4, UP, 0));
		hang(at(4, UP, 0), 5);
		ctx.runOnClient(mc -> mc.level.removeEntity(FpvSession.get().drone().getId(), Entity.RemovalReason.DISCARDED));
		waitUntil("the goggles come off", 5, () -> !flying());
		long since = System.nanoTime();
		waitUntil("the server lets the drone go", 100, () -> !piloted(id));
		double seconds = (System.nanoTime() - since) / 1e9;
		assertTrue(overlay().contains("lost"), "and the pilot is told: " + overlay());
		say("a drone the pilot's game has lost is let go after %.1f s", seconds);
		assertTrue(seconds < 3, "that takes two seconds, not " + seconds);
		// Whoever asks for another flight in those two seconds gets it, and keeps it.
		clean();
		UUID other = drone(null);
		gogglesOn();
		takeOff(at(4, UP, 0));
		ctx.runOnClient(mc -> mc.level.removeEntity(FpvSession.get().drone().getId(), Entity.RemovalReason.DISCARDED));
		waitUntil("the goggles come off again", 5, () -> !flying());
		onServer((level, player) -> level.getEntity(other).discard());
		drone(null);
		gogglesOn();
		ctx.waitTicks(80);
		assertTrue(flying(), "the next flight isn't ended by that");
		gogglesOff();
	}

	/** The server says that a flight begins, but the drone never comes. */
	private void neverThere() {
		onServer((level, player) -> Net.send(player, new ModPayloads.SessionStartS2C(987_654, player.getX(), player.getY(), player.getZ(), 0, 100)));
		ctx.waitTicks(80);
		assertTrue(!flying() && overlay().contains("lost"), "the pilot is told that there's no drone: " + overlay());
	}

	/** A radio's sticks aren't among what Minecraft counts as activity, and servers may kick players who are idle. */
	private void idle() {
		drone(null);
		gogglesOn();
		ctx.waitTicks(10);
		long parked = body(ServerPlayer::getLastActionTime);
		ctx.waitTicks(60);
		assertTrue(body(ServerPlayer::getLastActionTime) == parked, "goggles on and nothing else is idle");
		takeOff(at(4, UP, 0));
		long armed = body(ServerPlayer::getLastActionTime);
		hang(at(4, UP, 0), 60);
		long flown = body(ServerPlayer::getLastActionTime);
		assertTrue(flown - armed > 2000, "flying isn't: the last action was " + (flown - armed) + " ms later after 60 ticks");
		gogglesOff();
	}

	/** Whoever is running and jumping when the goggles go on comes to a stop: their hands are on the radio now. */
	private void keys() {
		drone(null);
		tp(feet, 0, 0); // (south, away from the drone; there are eight blocks of ground)
		ctx.waitTicks(5);
		ctx.getInput().holdKey(options -> options.keyUp);
		ctx.getInput().holdKey(options -> options.keyJump);
		ctx.waitTicks(4);
		Vec3 ran = body(Entity::position);
		gogglesOn();
		ctx.getInput().releaseKey(options -> options.keyUp);
		ctx.getInput().releaseKey(options -> options.keyJump);
		ctx.waitTicks(20);
		Vec3 stopped = body(Entity::position);
		double highest = 0;
		for (int i = 0; i < 40; i++) {
			ctx.waitTicks(1);
			highest = Math.max(highest, body(Entity::getY) - feet.getY());
		}
		Vec3 later = body(Entity::position);
		gogglesOff();
		assertTrue(ran.z > feet.getZ() + 0.6, "they should have been running: " + ran.z);
		assertTrue(highest < 0.01, "they don't go on jumping: " + highest + " blocks up");
		assertTrue(later.distanceTo(stopped) < 0.01 && stopped.distanceTo(ran) < 2, "nor running: " + stopped.subtract(ran) + ", then " + later.subtract(stopped));
	}

	/** Each time the drone comes into another chunk, the server looks at every entity in the world for its pilot. With 500 of them that may take no more than a hundredth of a tick. */
	private void cost() {
		UUID id = drone(null);
		command("kill @e[type=interaction]");
		onServer((level, player) -> {
			//? if >=26.1 {
			var type = net.minecraft.world.entity.EntityTypes.INTERACTION;
			//?} else {
			/*var type = EntityType.INTERACTION;
			*///?}
			for (int i = 0; i < 500; i++) {
				Entity e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				e.setPos(at(i % 170, 2 + i % 9, i % 13 - 6));
				level.addFreshEntity(e);
			}
		});
		gogglesOn();
		takeOff(at(4, UP, 0));
		flyOut(() -> true);
		double[] took = server((level, player) -> {
			var all = new java.util.ArrayList<TrackedByPilots>();
			((it.unimi.dsi.fastutil.ints.Int2ObjectMap<?>) read(level.getChunkSource().chunkMap, "entityMap")).values().forEach(e -> all.add((TrackedByPilots) e));
			double[] ms = new double[201];
			for (int i = 0; i < ms.length; i++) {
				long start = System.nanoTime();
				all.forEach(e -> e.blockflight$look(player));
				ms[i] = (System.nanoTime() - start) / 1e6;
			}
			java.util.Arrays.sort(ms);
			return new double[] {all.size(), ms[ms.length / 2], ms[ms.length - 1]};
		});
		gogglesOff();
		command("kill @e[type=interaction]");
		say("one look at %.0f entities: %.3f ms, at worst %.3f ms", took[0], took[1], took[2]);
		assertTrue(took[0] >= 500 && took[1] < 1, "a look at " + (int) took[0] + " entities takes " + took[1] + " ms");
		assertTrue(!gone(id), "the drone is still there");
	}

	/** While the pilot looks through the goggles, their body is still pushed around and falls. */
	private void body() {
		put(feet, Blocks.STONE);
		tp(feet.above(), 180, 0);
		ctx.waitTicks(10);
		drone(null);
		gogglesOn();
		takeOff(at(4, UP, 0));
		double y = body(Entity::getY);
		put(feet, Blocks.AIR);
		hang(at(4, UP, 0), 20);
		double fallen = y - body(Entity::getY);
		assertTrue(Math.abs(fallen - 1) < 0.01, "the block under them is gone, so they fall: " + fallen);
		Vec3 stood = body(Entity::position);
		// A hit from the west: this is what Minecraft tells the player's game then.
		onServer((level, player) -> player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), new Vec3(0.5, 0.35, 0))));
		hang(at(4, UP, 0), 30);
		Vec3 pushed = body(Entity::position);
		assertTrue(pushed.x - stood.x > 0.8, "a hit pushes them: " + pushed.subtract(stood));
		gogglesOff();
		ctx.waitTicks(5);
		double apart = ctx.computeOnClient(mc -> mc.player.position()).distanceTo(body(Entity::position));
		assertTrue(apart < 0.05 && body(Entity::position).distanceTo(pushed) < 0.05, "and they're where they were pushed to when the goggles come off: " + apart);
	}
}
