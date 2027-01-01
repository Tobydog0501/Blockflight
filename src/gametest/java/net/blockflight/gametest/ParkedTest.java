package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.enterQuickDeploy;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.UUID;
import java.util.function.Function;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.FiberEntity;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** A drone that nobody flies: in a stream, when something pushes it, right-clicked with things in hand, called back with its fiber on, and with a name. */
final class ParkedTest extends TestSite {
	private ParkedTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2900, 0, 1100));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new ParkedTest(ctx, world).run();
	}

	@Override
	void test() {
		fresh("stream", this::stream);
		fresh("push", this::push);
		fresh("hands", this::hands);
		fresh("recall", this::recall);
		fresh("name", this::name);
	}

	// ------------------------------------------------------------------ helpers

	/** A step on an empty site: what the one before has built or left there is gone. */
	private void fresh(String name, Runnable what) {
		step(name, () -> {
			clean();
			tp(feet, 180, 0);
			ctx.waitTicks(5);
			what.run();
		});
	}

	private UUID drone(Vec3 where) {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, where, Frame.FIVE, true, null, null));
		waitUntil("the drone rests", 100, () -> on(id, DroneEntity::isResting));
		return id;
	}

	private <T> T on(UUID drone, Function<DroneEntity, T> what) {
		return server((level, player) -> what.apply((DroneEntity) level.getEntity(drone)));
	}

	private void hold(Item item) {
		onServer((level, player) -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item)));
		ctx.waitTicks(5);
	}

	/** How near any fiber comes to a point. */
	private double closestFiber(Vec3 to) {
		return server((level, player) -> {
			double best = 1e9;
			for (FiberEntity f : level.getEntitiesOfClass(FiberEntity.class, player.getBoundingBox().inflate(200))) {
				double[] p = f.points(0);
				for (int i = 0; i < p.length; i += 3) best = Math.min(best, to.distanceTo(new Vec3(p[i], p[i + 1], p[i + 2])));
			}
			return best;
		});
	}

	// ------------------------------------------------------------------ tests

	/** Minecraft pushes everything in a stream a little each tick. That may not add up while the drone lies there, and come out when somebody puts on the goggles. */
	private void stream() {
		onServer((level, player) -> {
			setBox(level, feet.offset(-1, 0, -15), feet.offset(1, 1, -4), Blocks.STONE);
			setBox(level, feet.offset(0, 0, -14), feet.offset(0, 1, -5), Blocks.AIR);
			level.setBlock(feet.offset(0, 0, -14), Blocks.WATER.defaultBlockState(), 3);
		});
		ctx.waitTicks(60);
		UUID id = drone(at(0, 0, -10));
		Vec3 lay = on(id, Entity::position);
		ctx.waitTicks(200);
		assertTrue(on(id, Entity::isInWater), "it should lie in the stream");
		assertTrue(on(id, Entity::position).distanceTo(lay) < 0.01, "where it stays");
		double stored = on(id, d -> d.getDeltaMovement().length()) * 20;
		ctx.takeScreenshot("98-in-a-stream");
		gogglesOn();
		ctx.waitTicks(20);
		double moved = ctx.computeOnClient(mc -> new Vec3(FpvSession.get().state().pos.x, 0, FpvSession.get().state().pos.z)).distanceTo(new Vec3(lay.x, 0, lay.z));
		gogglesOff();
		say("10 s in a stream: %.2f m/s stored, moved %.2f blocks with the goggles on", stored, moved);
		assertTrue(stored < 0.05 && moved < 0.1, "10 s in a stream: " + stored + " m/s stored, and with the goggles on it moves " + moved + " blocks");
	}

	/** Something shoves it, a wind charge or a piston: it goes at once, and comes to rest again. */
	private void push() {
		UUID id = drone(at(0, 0, -6));
		Vec3 lay = on(id, Entity::position);
		onServer((level, player) -> level.getEntity(id).push(0.4, 0.3, 0));
		ctx.waitTicks(8);
		double gone = on(id, Entity::position).distanceTo(lay);
		assertTrue(gone > 0.8, "8 m/s to the side and 6 up: after 8 ticks it's " + gone + " blocks away");
		int ticks = waitUntil("it rests again", 200, () -> on(id, DroneEntity::isResting));
		double left = on(id, d -> d.getDeltaMovement().length());
		assertTrue(left < 0.001, "with nothing left of the push: " + left);
		say("a push: %.1f blocks away after 8 ticks, at rest after %d more", gone, ticks);
	}

	private boolean aimed() {
		return ctx.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof DroneEntity);
	}

	/** A real right click on the drone two blocks north, with what's in the hand. */
	private void click(Item held, boolean sneaking) {
		hold(held);
		if (sneaking) ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(4);
		// (One can look through between its arms.)
		for (int pitch = 28; pitch <= 46 && !aimed(); pitch++) {
			tp(feet, 180, pitch);
			ctx.waitTicks(3);
		}
		assertTrue(aimed(), "the player should look at the drone");
		assertTrue(ctx.computeOnClient(mc -> mc.player.getMainHandItem().is(held) || held == Items.AIR && mc.player.getMainHandItem().isEmpty()), "with this in the hand: " + held);
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(6);
		if (sneaking) ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(4);
	}

	/** With a sword or a block in the right hand and nothing in the left one, Minecraft tries the left one next. That isn't an empty hand. */
	private void hands() {
		UUID id = drone(at(0, 0, -2));
		for (Item item : new Item[] {Items.IRON_SWORD, Items.STONE}) {
			for (boolean sneaking : new boolean[] {false, true}) {
				click(item, sneaking);
				String how = item + (sneaking ? ", sneaking" : "");
				assertTrue(!gone(id), "the drone stays where it is: " + how);
				assertTrue(on(id, DroneEntity::hasBattery), "its battery stays in: " + how);
			}
		}
		click(Items.AIR, false);
		assertTrue(!gone(id) && !on(id, DroneEntity::hasBattery), "an empty hand takes the battery out; the player has " + server((level, player) -> player.getInventory().getNonEquipmentItems()));
		click(Items.AIR, true);
		assertTrue(gone(id), "and picks the drone up when sneaking");
	}

	/** Quick deploy fetches the player's own 5". If that has a fiber on, the line it flew with stays where it is. */
	private void recall() {
		UUID id = drone(at(0, 0, -3));
		onServer((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FIBER_SPOOL));
			//? if >=26.1 {
			level.getEntity(id).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			//?} else {
			/*level.getEntity(id).interact(player, InteractionHand.MAIN_HAND);
			*///?}
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
		ctx.waitTicks(5);
		assertTrue(on(id, DroneEntity::onFiber), "it should have a fiber on");
		// 20 blocks north, then 20 east. The straight way back leads over a place that's ten blocks from all of that.
		gogglesOn();
		takeOff(at(0, 3, -3));
		for (double north = 3; north <= 20; north += 0.5) hang(at(0, 3, -north), 1);
		for (double east = 0; east <= 20; east += 0.5) hang(at(east, 3, -20), 1);
		gogglesOff();
		waitUntil("it lies there", 200, () -> on(id, DroneEntity::isResting));
		ctx.waitTicks(40);
		assertTrue(closestFiber(at(10, 0, -20)) < 2 && closestFiber(at(10, 1, -10)) > 6, "the fiber lies where it flew: " + closestFiber(at(10, 0, -20)) + ", " + closestFiber(at(10, 1, -10)));
		enterQuickDeploy(ctx);
		assertTrue(flown().equals(id), "quick deploy should fetch this drone");
		takeOff(at(0, 1, -2));
		hang(at(0, 1, -2), 10);
		double across = closestFiber(at(10, 1, -10));
		double old = closestFiber(at(10, 0, -20));
		gogglesOff();
		assertTrue(old < 2, "the old fiber stays: " + old);
		assertTrue(across > 6, "and there's none across the land, from there to here: " + across + " blocks from the middle of that way");
	}

	/** From an anvil. A boat keeps its name, too. */
	private void name() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			ItemStack stack = new ItemStack(ModItems.drone(Frame.FIVE));
			stack.set(DataComponents.CUSTOM_NAME, Component.literal("Bumblebee"));
			clickBlock(player, stack, feet.offset(0, -1, -3));
		});
		ctx.waitTicks(20);
		UUID id = server((level, player) -> {
			var there = level.getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(8));
			assertTrue(there.size() == 1, "one drone should stand there: " + there.size());
			return there.get(0).getUUID();
		});
		String name = on(id, d -> d.hasCustomName() ? d.getCustomName().getString() : "none");
		assertTrue(name.equals("Bumblebee"), "the drone that's put down has the item's name: " + name);
		String back = on(id, d -> d.droneStack().getHoverName().getString());
		assertTrue(back.equals("Bumblebee"), "and so has the item that it's picked up as: " + back);
		// One without a name stays one.
		UUID plain = drone(at(3, 0, -3));
		assertTrue(!on(plain, Entity::hasCustomName) && !on(plain, d -> d.droneStack().has(DataComponents.CUSTOM_NAME)), "a drone without a name has none");
	}
}
