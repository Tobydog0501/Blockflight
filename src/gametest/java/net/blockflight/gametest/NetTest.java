package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import java.util.List;
import java.util.UUID;
import net.blockflight.block.DroneNetBlock;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.render.OsdData;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.LostVideo;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.LevelCollider;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.FlightInput;
import net.blockflight.physics.Frame;
import net.blockflight.physics.ImpactFuse;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModItems;
import net.blockflight.server.WarheadEffects;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The Anti-Drone Net: how it's placed, who gets through and who doesn't, how a drone hangs in it and gets free, and what tears it. Cobwebs catch drones too. */
final class NetTest extends TestSite {
	/** The nets stand 4 blocks east of the player's line, facing east and west; the drones come from the west, nose first. */
	private static final int EAST = 4;

	private NetTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(1900, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new NetTest(ctx, world).run();
	}

	@Override
	void test() {
		placing();
		whoGetsThrough();
		catches();
		hangsWithoutItsPilot();
		cobweb();
		everyHitCounts();
		armedGoesOff();
		dropped();
		whatTearsIt();
		freecam();
	}

	private BlockState net(Direction.Axis axis) {
		return ModBlocks.DRONE_NET.defaultBlockState().setValue(DroneNetBlock.AXIS, axis);
	}

	private void nets(BlockPos a, BlockPos b, Direction.Axis axis) {
		onServer((level, player) -> {
			for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, net(axis), 2);
		});
		ctx.waitTicks(3);
	}

	private void wall() {
		nets(feet.offset(EAST, 0, -11), feet.offset(EAST, 6, -5), Direction.Axis.X);
	}

	private int count(Block block) {
		return server((level, player) -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(feet.offset(-20, 0, -28), feet.offset(20, 16, 4))) if (level.getBlockState(p).is(block)) n++;
			return n;
		});
	}

	private Direction.Axis axis(BlockPos pos) {
		return server((level, player) -> level.getBlockState(pos).is(ModBlocks.DRONE_NET) ? level.getBlockState(pos).getValue(DroneNetBlock.AXIS) : null);
	}

	/** A right-click on a block with a net, where the player is. at: where on it, from its middle. */
	private void click(BlockPos pos, Direction face, Vec3 at) {
		onServer((level, player) -> {
			ItemStack stack = new ItemStack(ModItems.DRONE_NET);
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
			player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(at), face, pos, false));
		});
	}

	private void placing() {
		BlockPos ground = feet.offset(0, -1, -3);
		BlockPos first = ground.above();
		click(ground, Direction.UP, new Vec3(0, 0.5, 0));
		assertTrue(axis(first) == Direction.Axis.Z, "looking north, it stands across: " + axis(first));
		// A click on it adds to the sheet, on the side the click was at, and past the ones that are there.
		click(first, Direction.SOUTH, new Vec3(0.1, 0.4, 0.03));
		assertTrue(axis(first.above()) == Direction.Axis.Z, "one above");
		click(first, Direction.SOUTH, new Vec3(0.1, 0.4, 0.03));
		assertTrue(axis(first.above(2)) == Direction.Axis.Z, "and the next above that");
		click(first, Direction.SOUTH, new Vec3(-0.4, 0.1, 0.03));
		assertTrue(axis(first.west()) == Direction.Axis.Z, "one beside it");
		tp(feet, 180, 80);
		ctx.waitTicks(2);
		click(ground.offset(5, 0, 0), Direction.UP, new Vec3(0, 0.5, 0));
		assertTrue(axis(first.offset(5, 0, 0)) == Direction.Axis.Y, "looking down, it lies flat");
		click(first.offset(5, 0, 0), Direction.UP, new Vec3(0.4, 0.03, 0.1));
		assertTrue(axis(first.offset(6, 0, 0)) == Direction.Axis.Y, "and goes on flat");
		assertTrue(count(ModBlocks.DRONE_NET) == 6, "six nets: " + count(ModBlocks.DRONE_NET));
		tp(feet, 180, 0);
		// How it looks, near and far.
		onServer((level, player) -> setBox(level, feet.offset(-1, 0, -4), feet.offset(9, 3, -2), Blocks.AIR));
		nets(feet.offset(-3, 0, -4), feet.offset(3, 5, -4), Direction.Axis.Z);
		nets(feet.offset(-24, 0, -30), feet.offset(24, 7, -30), Direction.Axis.Z);
		nets(feet.offset(-3, 6, -8), feet.offset(3, 6, -4), Direction.Axis.Y);
		onServer((level, player) -> player.getInventory().add(new ItemStack(ModItems.DRONE_NET, 8)));
		ctx.waitTicks(20);
		ctx.takeScreenshot("92-net");
		tp(feet.offset(0, 0, 0), 180, -25);
		ctx.waitTicks(3);
		ctx.takeScreenshot("92-net-roof");
		tp(feet, 180, 0);
		clean();
	}

	private void whoGetsThrough() {
		wall();
		Vec3 west = at(EAST - 2, 1.5, -8);
		boolean free = server((level, player) -> !level.getBlockCollisions(player, new AABB(feet).move(EAST, 1, -8)).iterator().hasNext());
		assertTrue(free, "a player walks through");
		command(String.format(java.util.Locale.ROOT, "summon minecraft:arrow %.2f %.2f %.2f {Motion:[1.5,0.1,0.0]}", west.x, west.y, west.z));
		ctx.waitTicks(10);
		double x = server((level, player) -> level.getEntitiesOfClass(AbstractArrow.class, new AABB(feet).inflate(60)).stream().mapToDouble(Entity::getX).max().orElse(-1));
		assertTrue(x > feet.getX() + EAST + 3, "an arrow flies through: it's at " + (x - feet.getX()));
		command("kill @e[type=arrow]");
		// This one is right in the sheet at the end of its first tick. Minecraft looks then whether it's in a block, and doesn't say that it's an arrow.
		Vec3 near = at(EAST - 1.5, 1.5, -8);
		command(String.format(java.util.Locale.ROOT, "summon minecraft:arrow %.2f %.2f %.2f {Motion:[1.5,0.1,0.0]}", near.x, near.y, near.z));
		ctx.waitTicks(10);
		x = server((level, player) -> level.getEntitiesOfClass(AbstractArrow.class, new AABB(feet).inflate(60)).stream().mapToDouble(Entity::getX).max().orElse(-1));
		assertTrue(x > feet.getX() + EAST + 3, "no arrow sticks in a net: it's at " + (x - feet.getX()));
		command("kill @e[type=arrow]");
	}

	private void giveRadio() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().add(new ItemStack(ModItems.RADIO));
		});
		ctx.waitTicks(3);
	}

	private UUID drone(Warhead warhead, List<Warhead> dropper) {
		return world.getServer().computeOnServer(srv -> spawnDrone(srv, at(0, 0, -3), Frame.FIVE, true, warhead, dropper));
	}

	private boolean tangled() {
		return ctx.computeOnClient(mc -> FpvSession.get().active() && FpvSession.get().state().tangled);
	}

	/** Lets it fly east from there at that speed, and then on by itself. */
	private void shoot(Vec3 from, double speed) {
		hang(from, 3);
		ctx.runOnClient(mc -> FpvSession.get().state().vel.set(speed, 0, 0));
	}

	private Vec3 where(UUID drone) {
		return server((level, player) -> level.getEntity(drone) instanceof DroneEntity d ? d.position() : null);
	}

	private void catches() {
		giveRadio();
		UUID id = drone(null, null);
		ctx.waitTicks(10);
		gogglesOn();
		Vec3 start = at(-6, 3, -8);
		takeOff(start);
		shoot(start, 20);
		waitUntil("the net should catch it", 40, this::tangled);
		ctx.waitTicks(20);
		Vec3 at = where(id);
		double gap = feet.getX() + EAST + 0.5 - at.x;
		assertTrue(gap > 0.05 && gap < 0.4, "it hangs at the net: " + gap);
		assertTrue(warning() == FpvSession.Warning.TANGLED && !ctx.computeOnClient(mc -> FpvSession.get().state().armed), "disarmed, and the goggles say why: " + warning());
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().worstPropHealth()) == 1, "nothing broke");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(3);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().state().armed) && tangled(), "it can't arm in there");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.runOnClient(mc -> OsdStore.get().blinkWarnings = false);
		ctx.waitTicks(2);
		ctx.takeScreenshot("92-tangled");
		ctx.runOnClient(mc -> OsdStore.get().blinkWarnings = true);
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.CHASE);
		ctx.waitTicks(3);
		ctx.takeScreenshot("92-tangled-from-behind");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		// In creative R brings it back.
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(5);
		assertTrue(!tangled() && where(id).distanceTo(at(0, 0, -3)) < 1.5, "R frees it in creative: " + where(id));
		gogglesOff();
		// In survival it doesn't.
		command("gamemode survival @a");
		ctx.waitTicks(5);
		onServer((level, player) -> player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES)));
		ctx.waitTicks(3);
		gogglesOn();
		takeOff(start);
		shoot(start, 20);
		waitUntil("the net should catch it again", 40, this::tangled);
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(5);
		assertTrue(tangled() && where(id).distanceTo(at) < 0.5, "R doesn't free it in survival: " + where(id));
		gogglesOff();
		command("gamemode creative @a");
		onServer((level, player) -> player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY));
		say("net: caught %.2f blocks from it", gap);
	}

	/** The drone from before still hangs there. */
	private void hangsWithoutItsPilot() {
		UUID id = server((level, player) -> DroneEntity.ownedBy(level, player.getUUID()).get(0).getUUID());
		Vec3 before = where(id);
		ctx.waitTicks(40);
		Vec3 after = where(id);
		assertTrue(before.distanceTo(after) < 0.01 && after.y > feet.getY() + 1, "it still hangs there: " + before + " -> " + after);
		gogglesOn();
		assertTrue(tangled() && warning() == FpvSession.Warning.TANGLED, "and is still caught for the next flight");
		gogglesOff();
		onServer((level, player) -> setBox(level, feet.offset(EAST, 0, -11), feet.offset(EAST, 6, -5), Blocks.AIR));
		waitUntil("without the net it falls", 60, () -> where(id).y < feet.getY() + 0.3);
		// One that nobody flies is caught as well.
		wall();
		onServer((level, player) -> {
			DroneEntity d = (DroneEntity) level.getEntity(id);
			d.discard();
		});
		UUID thrown = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(EAST - 3, 4, -8), Frame.FIVE, true, null, null));
		onServer((level, player) -> level.getEntity(thrown).setDeltaMovement(0.8, 0.1, 0));
		ctx.waitTicks(40);
		assertTrue(where(thrown).y > feet.getY() + 1.5, "a drone that nobody flies hangs in it: " + where(thrown));
		clean();
	}

	private void cobweb() {
		giveRadio();
		put(feet.offset(EAST, 3, -8), Blocks.COBWEB);
		drone(null, null);
		ctx.waitTicks(10);
		gogglesOn();
		Vec3 start = at(EAST - 2, 3.6, -8); // (near enough not to drop below it on the way)
		takeOff(start);
		shoot(start, 15);
		waitUntil("a cobweb should catch it", 40, this::tangled);
		gogglesOff();
		clean();
	}

	/** The physics alone against the real nets, from many distances: each hit with the nose has to set off an armed payload, and none gets through or comes loose. */
	private void everyHitCounts() {
		wall();
		double[] speeds = {3, 8, 20, 40};
		int[][] r = server((level, player) -> {
			int[][] out = new int[speeds.length][3];
			for (int k = 0; k < speeds.length; k++) {
				for (int i = 0; i < 500; i++) {
					LevelCollider collider = new LevelCollider(level);
					DroneProfile hardware = Frame.FIVE.hardware().copy();
					DroneState s = new DroneState();
					FlightInput in = new FlightInput();
					in.set(0, 0, 0, 0.5);
					Vec3 from = at(EAST - 0.9 + i * 0.0009, 3, -8);
					s.resetAt(from.x, from.y, from.z, -90);
					s.rot.rotateX(Math.toRadians(-hardware.cameraAngle));
					s.armed = true;
					s.vel.set(speeds[k], 0, 0);
					DronePhysics physics = new DronePhysics();
					DronePhysics.Event e = DronePhysics.Event.NONE;
					for (int n = 0; n < 1000 && e != DronePhysics.Event.TANGLED; n++) e = physics.step(s, in, hardware, collider);
					if (e != DronePhysics.Event.TANGLED) out[k][0]++;
					else if (!ImpactFuse.triggers(s.impactVelocity, s.rot, hardware.cameraAngle)) out[k][1]++;
					for (int n = 0; n < 20; n++) physics.step(s, in, hardware, collider);
					if (!s.tangled) out[k][2]++;
				}
			}
			return out;
		});
		StringBuilder said = new StringBuilder();
		int wrong = 0;
		for (int k = 0; k < speeds.length; k++) {
			said.append(String.format(java.util.Locale.ROOT, "%s%.0f m/s: %d got through, %d didn't go off, %d came loose", k > 0 ? "; " : "", speeds[k], r[k][0], r[k][1], r[k][2]));
			wrong += r[k][0] + r[k][1] + r[k][2];
		}
		say("net: of 500 armed hits each, %s", said);
		assertTrue(wrong == 0, "every hit with the nose has to set off an armed payload: " + said);
		clean();
	}

	private void armedGoesOff() {
		giveRadio();
		wall();
		int before = count(ModBlocks.DRONE_NET);
		UUID id = drone(Warhead.of(WarheadType.HE, 1), null);
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(at(-6, 3, -8));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(3);
		shoot(at(-6, 3, -8), 20);
		waitUntil("an armed one goes off at the net", 40, () -> gone(id));
		ctx.waitFor(mc -> !FpvSession.get().active() && !LostVideo.showing(), 80);
		int torn = before - count(ModBlocks.DRONE_NET);
		assertTrue(torn >= 1 && torn <= 25, "and tears a hole into it: " + torn + " of " + before);
		say("net: a 1 TNT HE warhead tears %d of %d nets", torn, before);
		command("kill @e[type=item]");
		clean();
	}

	private void dropped() {
		giveRadio();
		nets(feet.offset(-3, 8, -11), feet.offset(3, 8, -5), Direction.Axis.Y);
		int stone = count(Blocks.STONE);
		drone(null, List.of(Warhead.of(WarheadType.HE, 1)));
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(at(0, 13, -8));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		hang(at(0, 13, -8), 5);
		double lands = ctx.computeOnClient(mc -> OsdData.fromSession(FpvSession.get()).dropPoint[1]);
		assertTrue(Math.abs(lands - (feet.getY() + 8.55)) < 0.2, "the aim marker is on the net: " + (lands - feet.getY()));
		ctx.getInput().pressKey(Bindings.key(Action.DROP));
		int before = count(ModBlocks.DRONE_NET);
		for (int i = 0; i < 60 && count(ModBlocks.DRONE_NET) == before; i++) hang(at(0, 13, -8), 1);
		assertTrue(count(ModBlocks.DRONE_NET) < before, "a dropped warhead goes off at a net roof");
		assertTrue(count(Blocks.STONE) == stone, "the ground 8 blocks below doesn't feel it");
		gogglesOff();
		command("kill @e[type=item]");
		clean();
	}

	/** Sets a warhead off 2 blocks west of a net wall, with an iron golem 3 blocks behind it. Returns how many nets are gone, and what it hurt the golem. */
	private double[] blast(WarheadType type, int tnt, boolean nets) {
		if (nets) wall();
		int before = count(ModBlocks.DRONE_NET);
		Vec3 golem = at(EAST + 3, 0, -8);
		command(String.format(java.util.Locale.ROOT, "summon minecraft:iron_golem %.2f %.2f %.2f {NoAI:1b}", golem.x, golem.y, golem.z));
		ctx.waitTicks(3);
		double health = golem();
		onServer((level, player) -> {
			DroneEntity source = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			Vec3 at = at(EAST - 1, 1.2, -8);
			source.setPos(at);
			WarheadEffects.detonate(level, Warhead.of(type, tnt), source, null, at, new Vec3(1, 0, 0));
		});
		ctx.waitTicks(30);
		double[] out = {before - count(ModBlocks.DRONE_NET), health - golem()};
		onServer((level, player) -> level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new AABB(feet).inflate(60)).forEach(Entity::discard));
		clean();
		return out;
	}

	private double golem() {
		return server((level, player) -> level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new AABB(feet).inflate(40)).stream()
			.mapToDouble(g -> g.getHealth()).findFirst().orElse(0));
	}

	private void whatTearsIt() {
		for (WarheadType type : WarheadType.values()) {
			double[] with = blast(type, 4, true);
			double[] without = blast(type, 4, false);
			assertTrue(with[0] >= 1, type + " should tear nets that near: " + with[0]);
			assertTrue(without[1] > 1 && Math.abs(with[1] - without[1]) < 0.15 * without[1] + 1, type + ": nets shield nobody: " + with[1] + " with, " + without[1] + " without");
			say("net: %s 4 TNT a block away tears %.0f; behind it %.1f damage, without a net %.1f", type, with[0], with[1], without[1]);
		}
	}

	private void freecam() {
		wall();
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		onServer((level, player) -> player.getInventory().clearContent());
		ctx.waitTicks(3);
		gogglesOn();
		Vec3 start = at(-3, 3, -8);
		takeOff(start);
		shoot(start, 20);
		waitUntil("a Freecam flies through nets", 40, () -> ctx.computeOnClient(mc -> FpvSession.get().state().pos.x) > feet.getX() + EAST + 3);
		assertTrue(!tangled(), "and isn't caught");
		gogglesOff();
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
	}
}
