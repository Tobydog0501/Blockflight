package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.FiberEntity;
import net.blockflight.item.WarheadItem;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Fibers;
import net.blockflight.server.WarheadEffects;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The fiber behind a drone in the world: where it lies, that it leads to the pilot, that only shears and blasts close by cut it, what the pilot notices, that its big box is in
 * nobody's way, connecting it again, and how long it stays.
 */
final class FiberLineTest extends TestSite {
	private FiberLineTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2900, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FiberLineTest(ctx, world).run();
	}

	@Override
	void test() {
		step("where", this::where);
		step("cutting", this::cutting);
		step("projectiles", this::projectiles);
		step("blasts", this::blasts);
		step("f3b", this::hitboxesOnScreen);
		step("plate", this::pressurePlate);
		step("connecting", this::connecting);
		step("no-trouble", this::noTrouble);
		step("how-long", this::forHowLong);
	}

	// ------------------------------------------------------------------ helpers

	private UUID spoolDrone(Vec3 where) {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, where, Frame.FIVE, true, null, null));
		use(id, new ItemStack(ModItems.FIBER_SPOOL));
		ctx.waitTicks(10);
		return id;
	}

	private void use(UUID entity, ItemStack with) {
		onServer((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, with);
			//? if >=26.1 {
			level.getEntity(entity).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			//?} else {
			/*level.getEntity(entity).interact(player, InteractionHand.MAIN_HAND);
			*///?}
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
	}

	private <T> T on(UUID drone, Function<DroneEntity, T> what) {
		return server((level, player) -> what.apply((DroneEntity) level.getEntity(drone)));
	}

	private List<FiberEntity> pieces() {
		return server((level, player) -> level.getEntitiesOfClass(FiberEntity.class, player.getBoundingBox().inflate(200)));
	}

	/** All points of all pieces, x, y and z each, in no order. */
	private List<double[]> points() {
		return server((level, player) -> {
			List<double[]> out = new ArrayList<>();
			for (FiberEntity f : level.getEntitiesOfClass(FiberEntity.class, player.getBoundingBox().inflate(200))) {
				double[] at = f.points(0);
				for (int i = 0; i < at.length; i += 3) out.add(new double[] {at[i], at[i + 1], at[i + 2]});
			}
			return out;
		});
	}

	private double closest(Vec3 to) {
		return points().stream().mapToDouble(p -> to.distanceTo(new Vec3(p[0], p[1], p[2]))).min().orElse(1e9);
	}

	/** Everything off the site, fibers too. */
	private void sweep() {
		onServer((level, player) -> ServerConfig.get().fiberStaysMinutes = 0);
		ctx.waitTicks(25);
		onServer((level, player) -> ServerConfig.get().fiberStaysMinutes = 10);
		clean();
		assertTrue(pieces().isEmpty(), "with the rule at 0 there's none");
	}

	/** Flies from one point to another, half a block a tick. */
	private void fly(Vec3 from, Vec3 to) {
		int n = (int) Math.ceil(from.distanceTo(to) / 0.5);
		for (int i = 1; i <= n; i++) hang(from.lerp(to, (double) i / n), 1);
	}

	/** Off from the ground, up, and 24 blocks away over a house. Goggles on. */
	private UUID flight() {
		return flight(6);
	}

	/** The same way, this high. */
	private UUID flight(double up) {
		UUID id = spoolDrone(at(0, 0, -3));
		gogglesOn();
		takeOff(at(0, up, -4));
		fly(at(0, up, -4), at(3, up, -28));
		return id;
	}

	private boolean cut(UUID drone) {
		return on(drone, DroneEntity::fiberCut);
	}

	private void hold(InteractionHand hand, Item item) {
		onServer((level, player) -> player.setItemInHand(hand, new ItemStack(item)));
		ctx.waitTicks(5);
	}

	/** How much what the player holds there has been used. */
	private int wear(InteractionHand hand) {
		return server((level, player) -> player.getItemInHand(hand).getDamageValue());
	}

	private void click(int button) {
		ctx.getInput().pressMouse(button);
		ctx.waitTicks(5);
	}

	// ------------------------------------------------------------------ tests

	private void where() {
		onServer((level, player) -> setBox(level, feet.offset(-3, 0, -18), feet.offset(5, 2, -13), Blocks.OAK_PLANKS));
		UUID id = flight();
		assertTrue(!cut(id) && Fibers.count()[0] == 1, "one line, and it's whole");
		double high = points().stream().mapToDouble(p -> p[1]).max().orElse(0);
		assertTrue(high > feet.getY() + 4, "what was just laid still hangs in the air: " + high);
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.CHASE);
		hang(at(3, 6, -28), 5);
		ctx.takeScreenshot("96-fiber-behind-the-drone");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		gogglesOff();
		ctx.waitTicks(130);
		// (A block lower than its points: they lie 2 cm above what they lie on.)
		for (double[] p : points()) {
			boolean onRoof = p[2] > feet.getZ() - 18 && p[2] < feet.getZ() - 12 && p[0] > feet.getX() - 3 && p[0] < feet.getX() + 6;
			double ground = feet.getY() + (onRoof ? 3 : 0);
			boolean drone = p[2] < feet.getZ() - 26; // (Its last point is where the drone was let go, which has fallen since.)
			assertTrue(Math.abs(p[1] - 0.02 - ground) < 0.04 || drone, "it lies on the ground, or on the roof: " + java.util.Arrays.toString(p));
		}
		Vec3 pilot = server((level, player) -> player.position());
		assertTrue(closest(pilot) < 0.3, "it ends where the pilot stands: " + closest(pilot));
		Vec3 drone = on(id, DroneEntity::position);
		assertTrue(closest(drone) < 3, "and goes to the drone: " + closest(drone));
		int seen = ctx.computeOnClient(mc -> {
			int n = 0;
			for (var e : mc.level.entitiesForRendering()) if (e instanceof FiberEntity f && f.points(0).length >= 6) n++;
			return n;
		});
		assertTrue(seen == pieces().size() && seen >= 5, "the player's game knows all of it: " + seen + " of " + pieces().size());
		boolean same = ctx.computeOnClient(mc -> {
			for (var e : mc.level.entitiesForRendering()) {
				if (e instanceof FiberEntity f && f.points(0)[1] > feet.getY() + 3.2) return false;
			}
			return true;
		});
		assertTrue(same, "and has it on the ground too");
		tp(feet, 172, 12);
		ctx.waitTicks(5);
		ctx.takeScreenshot("96-fiber-on-the-ground");
		tp(feet.offset(-6, 0, -9), 250, 28);
		ctx.waitTicks(5);
		ctx.takeScreenshot("96-fiber-from-the-side");
		tp(feet, 180, 0);
		say("fiber: %d pieces for 30 blocks, %.2f blocks from the pilot's feet", seen, closest(pilot));
		sweep();
	}

	/** What the crosshair is on. */
	private boolean aimsAtFiber() {
		return ctx.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof FiberEntity);
	}

	/** Has the player look at the fiber on the ground beside them, this far north. */
	private void aim(int north) {
		for (int pitch = 30; pitch <= 60; pitch++) {
			tp(feet.offset(2, 0, -north), 90, pitch);
			ctx.waitTicks(3);
			if (aimsAtFiber()) return;
		}
		throw new AssertionError("the crosshair should find the fiber on the ground, " + north + " blocks north");
	}

	/** Through the player's own game: they look at it and click. Only shears find it, and cut it. */
	private void cutting() {
		UUID id = spoolDrone(at(0, 0, -3));
		gogglesOn();
		takeOff(at(0, 1, -4));
		fly(at(0, 1, -4), at(0, 1, -20));
		gogglesOff();
		ctx.waitTicks(40);
		command("gamemode survival @a");
		hold(InteractionHand.MAIN_HAND, Items.SHEARS);
		aim(8);
		ctx.takeScreenshot("96-fiber-aimed-at");
		for (Item other : new Item[] {Items.AIR, Items.IRON_SWORD, Items.IRON_PICKAXE}) {
			hold(InteractionHand.MAIN_HAND, other);
			assertTrue(ctx.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK), "with " + other + " the crosshair is on the block behind it");
			click(InputConstants.MOUSE_BUTTON_LEFT);
			click(InputConstants.MOUSE_BUTTON_RIGHT);
			assertTrue(!cut(id), other + " doesn't cut it");
		}
		hold(InteractionHand.MAIN_HAND, Items.SHEARS);
		assertTrue(aimsAtFiber(), "shears find it again");
		int before = pieces().size();
		click(InputConstants.MOUSE_BUTTON_LEFT);
		assertTrue(cut(id), "shears cut it");
		assertTrue(pieces().size() >= before, "both ends stay: " + before + " -> " + pieces().size());
		assertTrue(!aimsAtFiber(), "there's a gap where it was cut");
		assertTrue(wear(InteractionHand.MAIN_HAND) == 1, "that wears the shears: " + wear(InteractionHand.MAIN_HAND));
		ctx.takeScreenshot("96-fiber-cut");
		aim(11);
		click(InputConstants.MOUSE_BUTTON_RIGHT);
		assertTrue(!aimsAtFiber() && wear(InteractionHand.MAIN_HAND) == 2, "with the other button too: " + wear(InteractionHand.MAIN_HAND));
		// In the other hand, next to a sword
		hold(InteractionHand.MAIN_HAND, Items.IRON_SWORD);
		hold(InteractionHand.OFF_HAND, Items.SHEARS);
		int uses = 0;
		for (int button : new int[] {InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT}) {
			aim(13 + 2 * uses);
			click(button);
			uses++;
			assertTrue(!aimsAtFiber() && wear(InteractionHand.OFF_HAND) == uses && wear(InteractionHand.MAIN_HAND) == 0, "and from the off hand: " + wear(InteractionHand.OFF_HAND));
		}
		command("gamemode creative @a");
		hold(InteractionHand.OFF_HAND, Items.AIR);
		tp(feet, 180, 0);
		sweep();
	}

	/** An arrow from here, this fast. */
	private static UUID shoot(ServerLevel level, Vec3 from, Vec3 speed) {
		Arrow arrow = new Arrow(level, from.x, from.y, from.z, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
		arrow.setDeltaMovement(speed);
		level.addFreshEntity(arrow);
		return arrow.getUUID();
	}

	/** What somebody shoots at a drone, or at anything else, goes through its fiber: where that still hangs in the air, and where it lies. */
	private void projectiles() {
		UUID id = flight();
		// Straight across the middle of the highest bit of it, from two blocks beside it to two blocks behind it in one step.
		double[] m = new double[6];
		List<UUID> across = server((level, player) -> {
			for (FiberEntity f : level.getEntitiesOfClass(FiberEntity.class, player.getBoundingBox().inflate(200))) {
				double[] at = f.points(0);
				for (int i = 0; i + 5 < at.length; i += 3) {
					if ((at[i + 1] + at[i + 4]) / 2 > m[1]) for (int k = 0; k < 6; k++) m[k] = k < 3 ? (at[i + k] + at[i + 3 + k]) / 2 : at[i + k] - at[i + k - 3];
				}
			}
			Vec3 side = new Vec3(-m[5], 0, m[3]).normalize();
			List<UUID> out = new ArrayList<>();
			for (int i = 0; i < 4; i++) out.add(shoot(level, new Vec3(m[0], m[1] - 0.05 * i, m[2]).subtract(side.scale(2)), side.scale(4)));
			return out;
		});
		assertTrue(m[1] > feet.getY() + 4, "there's fiber in the air: " + m[1]);
		hang(at(3, 6, -28), 2);
		Vec3 middle = new Vec3(m[0], m[1], m[2]);
		Vec3 side = new Vec3(-m[5], 0, m[3]).normalize();
		List<Double> past = server((level, player) -> across.stream().map(a -> level.getEntity(a) == null ? -99 : level.getEntity(a).position().subtract(middle).dot(side)).toList());
		assertTrue(past.stream().allMatch(d -> d > 1.5), "arrows fly on through a fiber in the air: " + past);
		assertTrue(!cut(id), "and don't cut it");
		hang(at(3, 6, -28), 100);
		int before = pieces().size(); // (now that all of the flight has got to the server)
		// Down onto it, where it lies at x = 0.75
		Vec3 spot = at(0.75, 0, -10);
		List<UUID> down = server((level, player) -> {
			List<UUID> out = new ArrayList<>();
			for (int i = -2; i <= 2; i++) out.add(shoot(level, spot.add(0.1 * i, 4, 0), new Vec3(0, -2, 0)));
			return out;
		});
		hang(at(3, 6, -28), 15);
		List<Double> high = server((level, player) -> down.stream().map(a -> level.getEntity(a) == null ? 99 : level.getEntity(a).getY() - feet.getY()).toList());
		assertTrue(high.stream().allMatch(y -> y < 0.3), "arrows from above stick in the ground under it: " + high);
		assertTrue(!cut(id) && pieces().size() == before && warning() != FpvSession.Warning.NO_FIBER, "and it's still whole: " + before + " -> " + pieces().size() + ", " + warning());
		// TaCZ's bullets look for what can be picked, on the server. In singleplayer that's the same program as the player's game.
		hold(InteractionHand.MAIN_HAND, Items.SHEARS);
		assertTrue(server((level, player) -> level.getEntitiesOfClass(FiberEntity.class, player.getBoundingBox().inflate(200)).stream().noneMatch(Entity::isPickable)),
			"nor can anything on the server find it, whatever the player holds");
		hold(InteractionHand.MAIN_HAND, Items.AIR);
		gogglesOff();
		command("kill @e[type=arrow]");
		sweep();
	}

	/** Right beside it they tear it, a few blocks away they don't. All while it's flown on. */
	private void blasts() {
		for (String what : new String[] {"he", "thermobaric", "creeper", "tnt"}) {
			UUID id = flight(1);
			assertTrue(warning() != FpvSession.Warning.NO_FIBER, "the link is there");
			hang(at(3, 1, -28), 25);
			cutWith(what, 1.5);
			waitUntil(what + " cuts it", 40, () -> cut(id));
			hang(at(3, 1, -28), 3);
			assertTrue(warning() == FpvSession.Warning.NO_FIBER && ctx.computeOnClient(mc -> FpvSession.get().linkLost()), "the pilot has lost the link: " + warning());
			float left = on(id, DroneEntity::fiberLeft);
			fly(at(3, 1, -28), at(6, 1, -28));
			assertTrue(Math.abs(on(id, DroneEntity::fiberLeft) - left) < 1 && left > 300, "and no more of it comes off the spool: " + left);
			if (what.equals("he")) ctx.takeScreenshot("96-fiber-lost");
			gogglesOff();
			sweep();
		}
		UUID id = flight(1);
		hang(at(3, 1, -28), 25);
		List<String> tore = new ArrayList<>();
		for (String what : new String[] {"wind", "he", "thermobaric", "creeper", "tnt"}) {
			cutWith(what, what.equals("wind") ? 0.3 : 5);
			hang(at(3, 1, -28), 25);
			if (cut(id)) {
				tore.add(what);
				break;
			}
		}
		assertTrue(tore.isEmpty(), "a blast five blocks beside it, or a gust of wind, leaves it alone: " + tore);
		gogglesOff();
		sweep();
	}

	/** Over the ground between the pilot and the house, this many blocks beside the line: it lies at x = 0.75 there. Shears: right at it. */
	private void cutWith(String what, double beside) {
		Vec3 spot = at(0.75, 0, -10);
		Vec3 blast = spot.add(beside, 0.3, 0);
		switch (what) {
			case "shears" -> onServer((level, player) -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
				for (FiberEntity f : level.getEntitiesOfClass(FiberEntity.class, new net.minecraft.world.phys.AABB(spot, spot).inflate(1.5))) {
					//? if >=26.1 {
					f.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
					//?} else {
					/*f.interact(player, InteractionHand.MAIN_HAND);
					*///?}
				}
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});
			case "he" -> onServer((level, player) -> WarheadEffects.detonate(level, Warhead.of(WarheadType.HE, 1), player, player, blast, new Vec3(0, -1, 0)));
			case "thermobaric" -> onServer((level, player) -> WarheadEffects.detonate(level, Warhead.of(WarheadType.THERMAL, 1), player, player, blast, new Vec3(0, -1, 0)));
			case "wind" -> onServer((level, player) -> {
				//? if >=26.1 {
				Entity charge = net.minecraft.world.entity.EntityTypes.WIND_CHARGE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				//?} else {
				/*Entity charge = net.minecraft.world.entity.EntityType.WIND_CHARGE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				*///?}
				charge.setPos(blast.add(0, 1, 0));
				charge.setDeltaMovement(0, -1, 0);
				level.addFreshEntity(charge);
			});
			default -> onServer((level, player) -> level.explode(null, blast.x, blast.y, blast.z, what.equals("tnt") ? 4 : 3, net.minecraft.world.level.Level.ExplosionInteraction.NONE));
		}
	}

	/** The line of a flight whose drone is gone, on the ground. */
	private void lineOnTheGround() {
		UUID id = flight(1);
		gogglesOff();
		on(id, d -> {
			d.discard();
			return null;
		});
		ctx.waitTicks(30);
	}

	/** The box that Minecraft puts around a piece goes around a lot of air. F3+B doesn't show it. */
	private void hitboxesOnScreen() {
		lineOnTheGround();
		tp(feet.offset(-2, 0, -9), 270, 45);
		ctx.waitTicks(10);
		java.nio.file.Path without = FpvClientGameTest.lastFrame(ctx, "96-fiber-f3b-off");
		hitboxes(net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.ALWAYS_ON);
		java.nio.file.Path with = FpvClientGameTest.lastFrame(ctx, "96-fiber-f3b-on");
		hitboxes(net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.NEVER);
		int pixels = ViewsTest.pixelsThatDiffer(without, with, 0.6, 0.7);
		say("fiber: F3+B changes %d pixels", pixels);
		assertTrue(pixels < 10, "F3+B shows nothing around a fiber: " + pixels + " pixels are different");
		tp(feet, 180, 0);
		sweep();
	}

	private void hitboxes(net.minecraft.client.gui.components.debug.DebugScreenEntryStatus status) {
		ctx.runOnClient(mc -> mc.debugEntries.setStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES, status));
		ctx.waitTicks(5);
	}

	/** Nor does that box hold a pressure plate down. */
	private void pressurePlate() {
		BlockPos plate = BlockPos.containing(at(0.75, 0, -10));
		put(plate, Blocks.OAK_PRESSURE_PLATE);
		lineOnTheGround();
		assertTrue(is(plate, Blocks.OAK_PRESSURE_PLATE) && closest(Vec3.atBottomCenterOf(plate)) < 1.5, "a fiber lies over the plate: " + closest(Vec3.atBottomCenterOf(plate)));
		UUID item = server((level, player) -> {
			var stone = new net.minecraft.world.entity.item.ItemEntity(level, plate.getX() + 0.5, plate.getY() + 0.3, plate.getZ() + 0.5, new ItemStack(Items.STONE), 0, 0, 0);
			level.addFreshEntity(stone);
			return stone.getUUID();
		});
		waitUntil("an item presses the plate", 40, () -> pressed(plate));
		onServer((level, player) -> level.getEntity(item).discard());
		int ticks = waitUntil("the plate comes up again under a fiber", 80, () -> !pressed(plate));
		say("fiber: the plate under it came up after %d ticks", ticks);
		sweep();
	}

	private boolean pressed(BlockPos plate) {
		return server((level, player) -> level.getBlockState(plate).getValue(net.minecraft.world.level.block.PressurePlateBlock.POWERED));
	}

	private void connecting() {
		UUID id = flight();
		hang(at(3, 6, -28), 100);
		cutWith("shears", 0);
		ctx.waitTicks(3);
		assertTrue(cut(id), "it's cut");
		gogglesOff();
		ctx.waitTicks(40);
		int lines = Fibers.count()[0];
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitTicks(10);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "a drone at the other end of a cut fiber can't be reached");
		// Next to it it's plugged in again: a new line, the old one stays.
		Vec3 drone = on(id, DroneEntity::position);
		tp(BlockPos.containing(drone.x + 3, feet.getY(), drone.z + 3), 180, 0);
		ctx.waitTicks(5);
		gogglesOn();
		assertTrue(!cut(id) && Fibers.count()[0] == lines + 1, "within 8 blocks it gets a new one: " + Fibers.count()[0]);
		assertTrue(warning() != FpvSession.Warning.NO_FIBER, "and the link is back: " + warning());
		takeOff(at(3, 3, -26));
		gogglesOff();
		ctx.waitTicks(20);

		// Uncut, it goes on where the last flight ended, from wherever the pilot is now.
		lines = Fibers.count()[0];
		tp(feet.offset(-14, 0, -20), 180, 0);
		ctx.waitTicks(5);
		gogglesOn();
		Vec3 pilot = server((level, player) -> player.position());
		assertTrue(!cut(id) && Fibers.count()[0] == lines, "the same line goes on");
		assertTrue(closest(pilot) < 0.5, "and leads to where the pilot is now: " + closest(pilot));
		// R in creative: a new spool, and so a new line from the pilot.
		takeOff(at(-8, 4, -26));
		fly(at(-8, 4, -26), at(12, 4, -26));
		lines = Fibers.count()[0];
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(8);
		assertTrue(Fibers.count()[0] == lines + 1 && !cut(id) && on(id, DroneEntity::fiberLeft) > 380, "a reset drone has a new line: " + Fibers.count()[0] + ", " + on(id, DroneEntity::fiberLeft));
		gogglesOff();
		tp(feet, 180, 0);
		sweep();
	}

	/** An armed drone doesn't take a fiber for a target, and GPS Rescue flies home after a cut. */
	private void noTrouble() {
		UUID id = flight();
		gogglesOff();
		on(id, d -> {
			d.discard();
			return null;
		});
		ctx.waitTicks(100);
		assertTrue(!pieces().isEmpty(), "the fiber stays when the drone is gone");
		onServer((level, player) -> player.getInventory().clearContent());
		UUID bomb = spoolDrone(at(0, 0, -3));
		use(bomb, WarheadItem.stack(Warhead.of(WarheadType.HE, 1)));
		ctx.runOnClient(mc -> ClientConfig.get().failsafe = ClientConfig.FailsafeProcedure.GPS_RESCUE);
		gogglesOn();
		takeOff(at(0, 3, -10));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(3);
		assertTrue(on(bomb, DroneEntity::isPayloadArmed), "the payload is live");
		// Right across the old line and its own, close over the ground, nose first.
		for (int i = 0; i < 40; i++) hang(at(4 - 0.2 * i, 0.2, -9), 1);
		assertTrue(!gone(bomb), "a fiber doesn't set a warhead off");
		fly(at(-4, 0.2, -9), at(0, 8, -26));
		cutWith("shears", 0);
		ctx.waitTicks(10);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().rescuing()), "GPS Rescue takes over");
		gogglesOff();
		sweep();
	}

	private void forHowLong() {
		UUID id = flight();
		gogglesOff();
		ctx.waitTicks(25);
		onServer((level, player) -> ServerConfig.get().fiberStaysMinutes = 1);
		ctx.waitTicks(1100);
		assertTrue(!pieces().isEmpty(), "it stays for a minute after the flight");
		ctx.waitTicks(150);
		assertTrue(pieces().isEmpty() && Fibers.count()[0] == 0, "then it's gone: " + pieces().size());
		// And the drone can still be flown, on a new line that leads to it.
		gogglesOn();
		assertTrue(!cut(id) && closest(on(id, DroneEntity::position)) < 3, "a new line leads to the drone: " + closest(on(id, DroneEntity::position)));
		gogglesOff();
		sweep();
		onServer((level, player) -> ServerConfig.get().fiberStaysMinutes = 0);
		flight();
		assertTrue(pieces().isEmpty() && Fibers.count()[0] == 0, "a rule keeps fibers out of the world");
		gogglesOff();
		onServer((level, player) -> ServerConfig.get().fiberStaysMinutes = 10);
		onServer((level, player) -> player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
		sweep();
	}
}
