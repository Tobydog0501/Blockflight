package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.npc.CrewSpawner;
import net.blockflight.npc.DronePilots;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.blockflight.server.DirectionFinder;
import net.blockflight.server.PilotSessions;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
//? if >=26.1 {
import net.minecraft.world.entity.EntityTypes;
//?} else {
/*import net.minecraft.world.entity.EntityType;
*///?}
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Enemy drone crews: who they are, a scout's flight, being seen in the open and hidden under a roof, the armed drone that comes to where the player was and not to where they are,
 * what happens to it without its scout, near a jammer, a net or a player who shoots its pilot, what's left of them, and the rules.
 */
final class CrewTest extends TestSite {
	/** Where a pilot stands: this far north of the player. */
	private static final int FAR = 44;

	private CrewTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(3100, -60, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new CrewTest(ctx, world).run();
	}

	@Override
	void test() {
		command("difficulty normal");
		command("gamerule spawn_mobs false");
		command("gamemode survival @a");
		step("crew", this::crew);
		step("scout", this::scout);
		step("strike", this::strike);
		step("roof", this::roof);
		step("stopped", this::stopped);
		step("pilot", this::pilotKilled);
		step("rules", this::rules);
		step("coming", this::coming);
		step("summoned", this::summoned);
		step("moving-on", this::movingOn);
		command("gamemode creative @a");
	}

	// ------------------------------------------------------------------ helpers

	private static ItemStack drone(boolean armed) {
		ItemStack drone = new ItemStack(ModItems.DRONE);
		ItemData.set(drone, ModComponents.BATTERY_CHARGE, 1F);
		if (armed) ItemData.set(drone, ModComponents.WARHEAD, Warhead.of(WarheadType.HE, 1));
		return drone;
	}

	private UUID pilot(Vec3 at, ItemStack... drones) {
		return server((level, player) -> {
			//? if >=26.1 {
			Pillager p = EntityTypes.PILLAGER.create(level, EntitySpawnReason.COMMAND);
			//?} else {
			/*Pillager p = EntityType.PILLAGER.create(level, EntitySpawnReason.COMMAND);
			*///?}
			p.setPos(at);
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES));
			p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RADIO));
			for (ItemStack d : drones) p.getInventory().addItem(d);
			level.addFreshEntity(p);
			return p.getUUID();
		});
	}

	private <T> T mob(UUID id, Function<Pillager, T> what) {
		return server((level, player) -> level.getEntity(id) instanceof Pillager p ? what.apply(p) : null);
	}

	/** The drone that this pilot has in the air, or null. */
	private UUID flownBy(UUID pilot) {
		return mob(pilot, p -> DronePilots.drone(p) != null ? DronePilots.drone(p).getUUID() : null);
	}

	private Vec3 where(UUID drone) {
		return server((level, player) -> level.getEntity(drone) != null ? level.getEntity(drone).position() : null);
	}

	private Vec3 player() {
		return server((level, player) -> player.position());
	}

	private void stand(Vec3 at, float yaw, float pitch) {
		onServer((level, player) -> player.connection.teleport(at.x, at.y, at.z, yaw, pitch));
	}

	/** Full health, and still alive: a dead player would make every later step fail. */
	private void heal() {
		assertTrue(server((level, player) -> player.isAlive()), "the player is alive");
		onServer((level, player) -> {
			player.setHealth(20);
			player.getFoodData().setFoodLevel(20);
		});
	}

	/** Takes every mob, drone and thing off the field. */
	private void sweep() {
		command("kill @e[type=pillager]");
		ctx.waitTicks(25);
		onServer((level, player) -> {
			for (DroneEntity d : level.getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(150))) d.discard();
			for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(150))) i.discard();
			player.getInventory().clearContent();
			setBox(level, feet.offset(-24, 0, -32), feet.offset(24, 20, 8), Blocks.AIR);
			setBox(level, feet.offset(-24, -1, -32), feet.offset(24, -1, 8), Blocks.STONE);
		});
		stand(at(0, 0, 0), 180, 0);
		heal();
		ctx.waitTicks(5);
	}

	/** Soft ground: the smallest warhead there is leaves stone whole. */
	private void dirt() {
		onServer((level, player) -> setBox(level, feet.offset(-20, -3, -30), feet.offset(20, -1, 8), Blocks.DIRT));
	}

	/** How many blocks are missing in the ground. */
	private int blasts() {
		return server((level, player) -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(feet.offset(-20, -2, -30), feet.offset(20, -1, 8))) if (level.getBlockState(p).isAir()) n++;
			return n;
		});
	}

	// ------------------------------------------------------------------ tests

	private void crew() {
		stand(at(0, 0, 0), 180, 0);
		int n = server((level, player) -> CrewSpawner.spawn(level, feet.offset(0, 0, -FAR), level.getRandom()));
		assertTrue(n == 4, "four of them: " + n);
		List<Pillager> crew = server((level, player) -> level.getEntitiesOfClass(Pillager.class, new AABB(feet.offset(0, 0, -FAR)).inflate(12)));
		int scouts = 0;
		int armed = 0;
		int guards = 0;
		for (Pillager p : crew) {
			if (!DronePilots.isPilot(p)) {
				if (p.getMainHandItem().is(Items.CROSSBOW)) guards++;
				continue;
			}
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				ItemStack s = p.getInventory().getItem(i);
				if (s.isEmpty()) continue;
				Warhead w = ItemData.get(s, ModComponents.WARHEAD);
				if (w == null) scouts += s.getCount();
				else if (w.type() == WarheadType.HE && w.tnt() == 1) armed += s.getCount();
			}
		}
		assertTrue(scouts == 2 && armed == 2 && guards == 2, "two scouts, two armed ones on Normal, two guards: " + scouts + ", " + armed + ", " + guards);
		ctx.waitTicks(30);
		// Close up, without anything in the way.
		command("gamemode spectator @a");
		stand(at(5, 1, -FAR + 7), 145, 14);
		ctx.waitTicks(20);
		ctx.takeScreenshot("97-crew");
		// Face to face with one of the pilots.
		double[] face = server((level, player) -> {
			for (Pillager p : crew) {
				if (!DronePilots.isPilot(p)) continue;
				Vec3 look = Vec3.directionFromRotation(0, p.getYHeadRot());
				Vec3 eye = p.getEyePosition().add(look.scale(2.4));
				return new double[] {eye.x, eye.y - player.getEyeHeight() + 0.1, eye.z, p.getYHeadRot() + 180};
			}
			throw new AssertionError("no pilot");
		});
		stand(new Vec3(face[0], face[1], face[2]), (float) face[3], 12);
		ctx.waitTicks(10);
		ctx.takeScreenshot("97-crew-pilot");
		// All of it by itself: the horn, and the guards who come on foot to where the player was seen. (Without the armed drones: they'd be there first.)
		onServer((level, player) -> ServerConfig.get().enemyKamikazes = false);
		command("gamemode survival @a");
		Vec3 seen = at(0, 0, 0);
		stand(seen, 180, 0);
		List<UUID> onFoot = new ArrayList<>();
		for (Pillager p : crew) if (!DronePilots.isPilot(p)) onFoot.add(p.getUUID());
		Vec3[] stood = {mob(onFoot.get(0), Pillager::position), mob(onFoot.get(1), Pillager::position)};
		waitUntil("the guards are sent", 600, () -> mob(onFoot.get(0), p -> p.getPatrolTarget() != null && p.getPatrolTarget().closerToCenterThan(seen, 3)));
		stand(at(-22, 0, 6), 180, 0);
		ctx.waitTicks(200);
		int came = 0;
		for (int i = 0; i < 2; i++) {
			Vec3 now = mob(onFoot.get(i), Pillager::position);
			if (now != null && now.distanceTo(seen) < stood[i].distanceTo(seen) - 8) came++;
		}
		assertTrue(came > 0, "they come: " + mob(onFoot.get(0), Pillager::position) + ", " + mob(onFoot.get(1), Pillager::position));
		onServer((level, player) -> ServerConfig.get().enemyKamikazes = true);
		sweep();
	}

	private void scout() {
		onServer((level, player) -> {
			level.setBlock(feet.offset(6, 0, -6), ModBlocks.DRONE_RADAR.defaultBlockState(), 3);
			((RadarBlockEntity) level.getBlockEntity(feet.offset(6, 0, -6))).setOwner(player.getUUID());
		});
		stand(at(0, 0, 0), 180, -20);
		UUID pilot = pilot(at(0, 0, -FAR), drone(false));
		waitUntil("the scout sets off", 120, () -> flownBy(pilot) != null);
		UUID drone = flownBy(pilot);
		Vec3 start = where(drone);
		assertTrue(start.distanceTo(at(0, 0, -FAR)) < 6, "from beside its pilot: " + start);
		waitUntil("it gets to its circle", 300, () -> where(drone).y > feet.getY() + 20);
		ctx.waitTicks(60);
		// Round and round: its distance and its height stay as they are.
		double nearest = 1e9;
		double farthest = 0;
		double angle = 0;
		Vec3 last = where(drone);
		for (int i = 0; i < 60; i++) {
			ctx.waitTicks(5);
			Vec3 now = where(drone);
			double r = Math.hypot(now.x - at(0, 0, 0).x, now.z - at(0, 0, 0).z);
			nearest = Math.min(nearest, r);
			farthest = Math.max(farthest, r);
			angle += Math.abs(Math.atan2((now.x - at(0, 0, 0).x) * (last.z - at(0, 0, 0).z) - (now.z - at(0, 0, 0).z) * (last.x - at(0, 0, 0).x),
				(now.x - at(0, 0, 0).x) * (last.x - at(0, 0, 0).x) + (now.z - at(0, 0, 0).z) * (last.z - at(0, 0, 0).z)));
			assertTrue(Math.abs(now.y - feet.getY() - 22) < 1.5, "22 blocks up: " + (now.y - feet.getY()));
			last = now;
		}
		assertTrue(nearest > 19 && farthest < 24 && angle > 5, String.format(Locale.ROOT, "around the player: %.1f to %.1f blocks away, %.1f radians", nearest, farthest, angle));
		// Everything the player has works on it.
		assertTrue(server((level, player) -> ((RadarBlockEntity) level.getBlockEntity(feet.offset(6, 0, -6))).enemies().size()) == 1, "the radar has it as an enemy");
		assertTrue(server((level, player) -> PilotSessions.flownDrones(level).isEmpty() && !PilotSessions.airborneDrones(level).isEmpty()), "mobs don't shoot at it");
		double loud = server((level, player) -> DirectionFinder.loudest(level, player.getEyePosition(), at(0, 1.2, -FAR).subtract(player.getEyePosition()), player));
		assertTrue(loud > 9, "the finder hears its pilot: " + loud);
		int channel = server((level, player) -> ((DroneEntity) level.getEntity(drone)).videoChannel());
		assertTrue(channel >= 0 && channel < 7, "it sends its video: " + channel);
		ctx.takeScreenshot("97-scout-from-below");
		// Its picture in the player's goggles.
		ctx.runOnClient(mc -> ClientConfig.get().videoChannel = channel);
		onServer((level, player) -> player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES)));
		ctx.waitTicks(10);
		boolean on = ctx.computeOnClient(mc -> {
			boolean seen = !VideoReceiver.transmitting(mc).isEmpty();
			VideoReceiver.get().toggle();
			return seen;
		});
		assertTrue(on, "somebody is on air");
		ctx.waitTicks(30);
		ctx.takeScreenshot("97-scout-video");
		ctx.runOnClient(mc -> VideoReceiver.get().stop());
		onServer((level, player) -> player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
		say("scout: circles %.1f to %.1f blocks out, finder %.1f dB, on channel R%d", nearest, farthest, loud, channel + 1);
		sweep();
	}

	/** Waits until the pilot's armed drone is in the air. */
	private UUID armedOneSetsOff(UUID pilot, int most) {
		waitUntil("the armed drone sets off", most, () -> flownBy(pilot) != null);
		return flownBy(pilot);
	}

	private void strike() {
		// Somebody who runs isn't hit: it comes down where they were when it set off.
		dirt();
		UUID scout = pilot(at(-3, 0, -FAR), drone(false));
		UUID kamikaze = pilot(at(3, 0, -FAR), drone(true), drone(true));
		waitUntil("the scout sets off", 120, () -> flownBy(scout) != null);
		assertTrue(flownBy(kamikaze) == null, "the other one waits for what the scout sees");
		UUID armed = armedOneSetsOff(kamikaze, 700);
		Vec3 seen = player();
		assertTrue(server((level, player) -> ((DroneEntity) level.getEntity(armed)).isPayloadArmed()), "it's live");
		ctx.waitTicks(20);
		heal();
		stand(seen.add(14, 0, 4), 105, 0);
		ctx.waitTicks(30);
		ctx.takeScreenshot("97-kamikaze-on-its-way");
		Vec3[] at = {where(armed)};
		int ticks = waitUntil("it comes down", 300, () -> {
			Vec3 now = where(armed);
			if (now != null) at[0] = now;
			return now == null;
		});
		assertTrue(Math.hypot(at[0].x - seen.x, at[0].z - seen.z) < 3, "at the place where they were: " + at[0].subtract(seen));
		float health = server((level, player) -> player.getHealth());
		assertTrue(health == 20, "14 blocks further on nobody is hurt: " + health);
		int broken = blasts();
		assertTrue(broken > 0, "it leaves a crater");
		ctx.waitTicks(5);
		ctx.takeScreenshot("97-kamikaze-blast");

		// Somebody who stays near it is. (A direct hit kills, and the test needs them: they take three steps.)
		stand(at(-12, 0, -4), 180, 0);
		command("effect give @a resistance 60 2 true");
		heal();
		UUID second = armedOneSetsOff(kamikaze, 900);
		stand(player().add(3, 0, 0), 180, 0);
		waitUntil("the second one comes down", 400, () -> where(second) == null);
		ctx.waitTicks(3);
		health = server((level, player) -> player.getHealth());
		assertTrue(health < 19 && health > 0, "somebody three blocks beside it is hurt: " + health);
		say("kamikaze: down %.1f blocks from where the player was, %d ticks after they left; a crater of %d blocks", Math.hypot(at[0].x - seen.x, at[0].z - seen.z), ticks, broken);
		command("effect clear @a");
		sweep();
	}

	private void roof() {
		onServer((level, player) -> setBox(level, feet.offset(-6, 4, -6), feet.offset(6, 4, 6), Blocks.OAK_PLANKS));
		onServer((level, player) -> {
			setBox(level, feet.offset(-6, 0, -6), feet.offset(6, 3, -6), Blocks.OAK_PLANKS);
			setBox(level, feet.offset(-6, 0, 6), feet.offset(6, 3, 6), Blocks.OAK_PLANKS);
			setBox(level, feet.offset(-6, 0, -6), feet.offset(-6, 3, 6), Blocks.OAK_PLANKS);
			setBox(level, feet.offset(6, 0, -6), feet.offset(6, 3, 6), Blocks.OAK_PLANKS);
		});
		UUID scout = pilot(at(-3, 0, -FAR), drone(false));
		UUID kamikaze = pilot(at(3, 0, -FAR), drone(true));
		waitUntil("the scout sets off", 120, () -> flownBy(scout) != null);
		ctx.waitTicks(500);
		assertTrue(flownBy(kamikaze) == null, "a roof hides them");
		// In the dark it sees nobody either, unless they stand in a light.
		command("time set midnight");
		stand(at(12, 0, -10), 180, 0);
		ctx.waitTicks(250);
		assertTrue(flownBy(kamikaze) == null, "the night hides them");
		put(feet.offset(13, 0, -10), Blocks.GLOWSTONE);
		armedOneSetsOff(kamikaze, 400);
		stand(at(-12, 0, 5), 180, 0);
		command("time set noon");
		sweep();
	}

	/** Everything that stops an armed one: no scout, a jammer, a net. */
	private void stopped() {
		// Shot down in time, the scout has seen too little.
		UUID scout = pilot(at(-3, 0, -FAR), drone(false));
		UUID kamikaze = pilot(at(3, 0, -FAR), drone(true), drone(true));
		waitUntil("the scout is on its way", 300, () -> flownBy(scout) != null && where(flownBy(scout)).y > feet.getY() + 12);
		onServer((level, player) -> {
			DroneEntity d = (DroneEntity) level.getEntity(DronePilots.drone((Pillager) level.getEntity(scout)).getUUID());
			d.hurtServer(level, level.damageSources().playerAttack(player), 5);
		});
		ctx.waitTicks(300);
		assertTrue(flownBy(kamikaze) == null, "without a scout nothing comes");
		sweep();

		// A net over them.
		dirt();
		onServer((level, player) -> {
			var sheet = ModBlocks.DRONE_NET.defaultBlockState().setValue(net.blockflight.block.DroneNetBlock.AXIS, net.minecraft.core.Direction.Axis.Y);
			for (BlockPos p : BlockPos.betweenClosed(feet.offset(-6, 5, -6), feet.offset(6, 5, 6))) level.setBlock(p, sheet, 3);
		});
		pilot(at(-3, 0, -FAR), drone(false));
		UUID other = pilot(at(3, 0, -FAR), drone(true));
		UUID armed = armedOneSetsOff(other, 700);
		Vec3[] at = {where(armed)};
		waitUntil("it's stopped", 300, () -> {
			Vec3 now = where(armed);
			if (now != null) at[0] = now;
			return now == null;
		});
		assertTrue(at[0].y > feet.getY() + 4, "it goes off at the net: " + (at[0].y - feet.getY()) + ", health " + server((level, player) -> player.getHealth()));
		assertTrue(blasts() == 0, "and the ground is whole");
		sweep();

		// A jammer beside them: it falls before it's there.
		onServer((level, player) -> {
			level.setBlock(feet.offset(4, 0, -20), ModBlocks.DRONE_JAMMER.defaultBlockState(), 3);
			level.setBlock(feet.offset(5, 0, -20), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
		});
		UUID jammed = pilot(at(0, 0, -FAR), drone(false));
		waitUntil("the scout sets off", 120, () -> flownBy(jammed) != null);
		UUID scoutDrone = flownBy(jammed);
		waitUntil("it falls", 300, () -> flownBy(jammed) == null);
		ctx.waitTicks(60);
		Vec3 lies = where(scoutDrone);
		assertTrue(lies != null && lies.y < feet.getY() + 1, "a jammed one falls: " + lies);
		sweep();
	}

	private void pilotKilled() {
		UUID pilot = pilot(at(0, 0, -FAR), drone(false), drone(false));
		waitUntil("the scout is on its way", 300, () -> flownBy(pilot) != null && where(flownBy(pilot)).y > feet.getY() + 15);
		UUID drone = flownBy(pilot);
		onServer((level, player) -> level.getEntity(pilot).hurtServer(level, level.damageSources().playerAttack(player), 100));
		ctx.waitTicks(30);
		int dropped = server((level, player) -> {
			int n = 0;
			for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, new AABB(feet.offset(0, 0, -FAR)).inflate(6))) if (i.getItem().is(ModItems.DRONE)) n += i.getItem().getCount();
			return n;
		});
		assertTrue(dropped == 1, "the drone it still had falls to the ground: " + dropped);
		waitUntil("the scout lands by itself", 900, () -> server((level, player) -> level.getEntity(drone) instanceof DroneEntity d && !d.isFlown() && d.isResting()));
		Vec3 lies = where(drone);
		assertTrue(lies.distanceTo(at(0, 0, -FAR)) < 7, "where its pilot stood: " + lies);
		// It's anybody's now.
		stand(lies.add(3, 0, 3), 180, 0);
		onServer((level, player) -> {
			player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES));
			ItemStack radio = new ItemStack(ModItems.RADIO);
			net.blockflight.item.RadioItem.link(radio, (DroneEntity) level.getEntity(drone));
			player.getInventory().setItem(8, radio);
		});
		ctx.waitTicks(10);
		gogglesOn();
		assertTrue(flown().equals(drone), "the player flies it");
		float charge = server((level, player) -> ((DroneEntity) level.getEntity(drone)).batteryCharge());
		assertTrue(charge > 0.5 && charge < 1, "its pack isn't full any more: " + charge);
		gogglesOff();
		onServer((level, player) -> player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
		sweep();
	}

	private void rules() {
		// Without mob griefing nothing breaks, but it still hurts.
		command("gamerule mob_griefing false");
		dirt();
		command("effect give @a resistance 120 2 true");
		pilot(at(-3, 0, -FAR), drone(false));
		UUID kamikaze = pilot(at(3, 0, -FAR), drone(true));
		UUID armed = armedOneSetsOff(kamikaze, 700);
		stand(at(3, 0, 0), 180, 0);
		waitUntil("it comes down", 300, () -> where(armed) == null);
		ctx.waitTicks(3);
		assertTrue(blasts() == 0 && server((level, player) -> player.getHealth()) < 19, "it hurts and breaks nothing: " + blasts());
		command("gamerule mob_griefing true");
		command("effect clear @a");
		sweep();

		onServer((level, player) -> ServerConfig.get().enemyKamikazes = false);
		UUID scout = pilot(at(-3, 0, -FAR), drone(false));
		UUID idle = pilot(at(3, 0, -FAR), drone(true));
		waitUntil("the scout sets off", 120, () -> flownBy(scout) != null);
		ctx.waitTicks(400);
		assertTrue(flownBy(idle) == null, "a rule keeps armed ones down");
		onServer((level, player) -> ServerConfig.get().enemyKamikazes = true);
		// The world is closed, or everybody has gone: the drone goes back into its pilot's bag.
		UUID drone = flownBy(scout);
		assertTrue(drone != null, "it's still up there");
		onServer((level, player) -> DronePilots.onServerStopping());
		assertTrue(where(drone) == null && mob(scout, p -> p.getInventory().getItem(0).is(ModItems.DRONE)), "the scout is back in its pilot's bag");
		sweep();
	}

	/** After a quarter of an hour a crew packs up and goes. The test doesn't wait that long: it puts their clocks forward. */
	private void movingOn() {
		command("gamemode creative @a"); // (so that they have nothing to scout)
		server((level, player) -> CrewSpawner.spawn(level, feet.offset(0, 0, -FAR), level.getRandom()));
		UUID own = pilot(at(12, 0, -FAR), drone(false));
		ctx.waitTicks(20);
		List<UUID> crew = new ArrayList<>();
		onServer((level, player) -> {
			for (Pillager p : level.getEntitiesOfClass(Pillager.class, new AABB(feet.offset(0, 0, -FAR)).inflate(24))) if (!p.getUUID().equals(own)) crew.add(p.getUUID());
			try {
				var pilots = DronePilots.class.getDeclaredField("PILOTS");
				pilots.setAccessible(true);
				for (Object p : ((java.util.Map<?, ?>) pilots.get(null)).values()) {
					var here = p.getClass().getDeclaredField("here");
					here.setAccessible(true);
					here.setInt(p, 18001);
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		assertTrue(crew.size() == 4, "a whole crew: " + crew.size());
		ctx.waitTicks(10);
		int leaders = 0;
		for (UUID id : crew) {
			assertTrue(!mob(id, DronePilots::isPilot) && mob(id, p -> p.getPatrolTarget() != null), "an ordinary patrol from now on");
			if (!mob(id, Pillager::isPatrolLeader)) continue;
			leaders++;
			// (Only its leader knows where a patrol is going: it leads the others on from point to point.)
			assertTrue(mob(id, p -> !p.getPatrolTarget().closerToCenterThan(p.position(), 300)), "they're on their way somewhere else");
		}
		assertTrue(leaders == 1, "one of them leads: " + leaders);
		assertTrue(mob(own, DronePilots::isPilot), "a pilot that a map has put there stays");
		List<Vec3> stood = new ArrayList<>();
		for (UUID id : crew) stood.add(mob(id, Pillager::position));
		ctx.waitTicks(300);
		int gone = 0;
		for (int i = 0; i < 4; i++) {
			Vec3 now = mob(crew.get(i), Pillager::position);
			if (now == null || now.distanceTo(stood.get(i)) > 8) gone++;
		}
		assertTrue(gone >= 3, "and they walk off: " + gone + " of 4");
		command("gamemode survival @a");
		sweep();
	}

	/** The command in the README: a map's own pilot. */
	private void summoned() {
		stand(at(0, 0, 0), 180, 0);
		command(String.format(Locale.ROOT, "summon pillager %d %d %d {equipment:{head:{id:\"blockflight:goggles\"},mainhand:{id:\"blockflight:radio\"}},"
			+ "Inventory:[{id:\"blockflight:drone\",components:{\"blockflight:battery_charge\":1.0f}}]}", feet.getX(), feet.getY(), feet.getZ() - FAR));
		ctx.waitTicks(5);
		UUID pilot = server((level, player) -> level.getEntitiesOfClass(Pillager.class, new AABB(feet.offset(0, 0, -FAR)).inflate(8)).get(0).getUUID());
		waitUntil("the summoned pilot's scout sets off", 200, () -> flownBy(pilot) != null);
		sweep();
	}

	private void coming() {
		long old = 5 * 24000;
		assertTrue(server((level, player) -> CrewSpawner.allowed(level, old)), "from the third day on crews may come");
		assertTrue(!server((level, player) -> CrewSpawner.allowed(level, 24000)), "not before");
		command("gamerule spawn_patrols false");
		assertTrue(!server((level, player) -> CrewSpawner.allowed(level, old)), "nor where there are no patrols");
		command("gamerule spawn_patrols true");
		command("time set midnight");
		ctx.waitTicks(3);
		assertTrue(!server((level, player) -> CrewSpawner.allowed(level, old)), "nor at night");
		command("time set noon");
		command("difficulty peaceful");
		assertTrue(!server((level, player) -> CrewSpawner.allowed(level, old)), "nor on Peaceful");
		command("difficulty hard");
		ctx.waitTicks(3);
		boolean[] came = {false};
		for (int i = 0; i < 10 && !came[0]; i++) came[0] = server((level, player) -> CrewSpawner.tryNow(level, old));
		assertTrue(came[0], "one comes to a player in the open");
		List<Double> far = server((level, player) -> {
			List<Double> out = new ArrayList<>();
			for (Pillager p : level.getEntitiesOfClass(Pillager.class, player.getBoundingBox().inflate(120))) out.add((double) p.distanceTo(player));
			return out;
		});
		assertTrue(far.size() == 4 && far.stream().allMatch(d -> d > 40 && d < 90), "48 to 80 blocks away: " + far);
		int armed = server((level, player) -> {
			int n = 0;
			for (Pillager p : level.getEntitiesOfClass(Pillager.class, player.getBoundingBox().inflate(120))) {
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (ItemData.has(p.getInventory().getItem(i), ModComponents.WARHEAD)) n += p.getInventory().getItem(i).getCount();
			}
			return n;
		});
		assertTrue(armed == 3, "three armed drones on Hard: " + armed);
		command("difficulty normal");
		assertTrue(ctx.computeOnClient(mc -> !FpvSession.get().active()), "nothing left open");
		sweep();
	}
}
