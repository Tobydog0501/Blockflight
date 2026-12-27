package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import java.util.UUID;
import java.util.function.Function;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.FiberSpoolItem;
import net.blockflight.item.WarheadItem;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The Fiber Spool: fitting it, what it weighs, that nothing jams or weakens the link or shows it to others, how it's used up, and what happens then. */
final class FiberTest extends TestSite {
	private FiberTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2100, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FiberTest(ctx, world).run();
	}

	@Override
	void test() {
		fitting();
		nothingDisturbsIt();
		usedUp();
		survival();
		onServer((level, player) -> ServerConfig.get().fiberLength = 400);
	}

	private void giveRadio() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		ctx.waitTicks(3);
	}

	private UUID drone(Frame frame) {
		return world.getServer().computeOnServer(srv -> spawnDrone(srv, at(0, 0, -3), frame, true, null, null));
	}

	private <T> T on(UUID drone, Function<DroneEntity, T> what) {
		return server((level, player) -> what.apply((DroneEntity) level.getEntity(drone)));
	}

	/** Right-clicks the drone with this (one of it), or with an empty hand. What's in the hand afterwards. */
	private ItemStack click(UUID drone, ItemStack with) {
		return server((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, with);
			//? if >=26.1 {
			level.getEntity(drone).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			//?} else {
			/*level.getEntity(drone).interact(player, InteractionHand.MAIN_HAND);
			*///?}
			return player.getMainHandItem().copy();
		});
	}

	private ItemStack inBag(net.minecraft.world.item.Item item) {
		return server((level, player) -> {
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				if (player.getInventory().getItem(i).is(item)) return player.getInventory().getItem(i).copy();
			}
			return ItemStack.EMPTY;
		});
	}

	private float left() {
		return ctx.computeOnClient(mc -> FpvSession.get().drone().fiberLeft());
	}

	/** Flies on from there, 1 block a tick to the west and back. */
	private void fly(Vec3 from, int blocks) {
		for (int i = 0; i < blocks; i++) {
			int out = i % 40;
			hang(from.add(-(out < 20 ? out : 40 - out), 0, 0), 1);
		}
	}

	private void fitting() {
		giveRadio();
		UUID small = drone(Frame.THREE);
		click(small, new ItemStack(ModItems.FIBER_SPOOL));
		assertTrue(!on(small, DroneEntity::onFiber), "a 3\" can't lift a spool");
		on(small, d -> {
			d.discard();
			return null;
		});
		UUID id = drone(Frame.FIVE);
		click(id, new ItemStack(ModItems.VTX_1W));
		click(id, new ItemStack(ModItems.FIBER_SPOOL));
		assertTrue(on(id, DroneEntity::onFiber) && on(id, DroneEntity::effectiveVtx) == Vtx.FIBER, "a 5\" can");
		assertTrue(!inBag(ModItems.VTX_1W).isEmpty(), "the transmitter that was on it comes back");
		assertTrue(on(id, DroneEntity::payloadGrams) == 300 && on(id, DroneEntity::fiberLeft) == 400, "300 g, 400 blocks: " + on(id, DroneEntity::fiberLeft));
		click(id, WarheadItem.stack(Warhead.of(WarheadType.HE, 3)));
		assertTrue(!on(id, DroneEntity::isKamikaze), "900 g next to it is too much");
		click(id, WarheadItem.stack(Warhead.of(WarheadType.HE, 2)));
		assertTrue(on(id, DroneEntity::isKamikaze) && on(id, DroneEntity::warheadGrams) == 600, "600 g goes: " + on(id, DroneEntity::warheadGrams));
		click(id, new ItemStack(ModItems.VTX_1G3));
		assertTrue(on(id, DroneEntity::onFiber), "a transmitter doesn't go on top of it");
		ctx.waitTicks(10);
		tp(feet, 180, 25);
		ctx.waitTicks(5);
		ctx.takeScreenshot("93-fiber-drone");
		tp(feet, 180, 0);
		click(id, ItemStack.EMPTY);
		assertTrue(!on(id, DroneEntity::isKamikaze), "an empty hand takes the warhead off first");
		onServer((level, player) -> player.getInventory().clearContent());
		click(id, ItemStack.EMPTY);
		assertTrue(!on(id, DroneEntity::onFiber) && FiberSpoolItem.left(inBag(ModItems.FIBER_SPOOL)) == 1, "then the spool, still full");
		assertTrue(on(id, DroneEntity::payloadGrams) == 0, "and its weight");
		clean();
	}

	private void nothingDisturbsIt() {
		giveRadio();
		// The pilot in an iron hut, a jammer beside the drone.
		onServer((level, player) -> {
			setBox(level, feet.offset(-2, 0, -2), feet.offset(2, 3, 2), Blocks.IRON_BLOCK);
			setBox(level, feet.offset(-1, 0, -1), feet.offset(1, 2, 1), Blocks.AIR);
			level.setBlock(feet.offset(3, 0, -14), ModBlocks.DRONE_JAMMER.defaultBlockState(), 3);
			level.setBlock(feet.offset(4, 0, -14), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
		});
		Vec3 hover = at(0, 3, -14);
		UUID radio = drone(Frame.FIVE);
		ctx.waitTicks(10);
		gogglesOn();
		hang(hover, 30);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().linkLost()), "a drone with a radio link is lost here");
		gogglesOff();
		on(radio, d -> {
			d.discard();
			return null;
		});
		giveRadio();
		UUID id = drone(Frame.FIVE);
		click(id, new ItemStack(ModItems.FIBER_SPOOL));
		onServer((level, player) -> player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(hover);
		hang(hover, 30);
		double signal = ctx.computeOnClient(mc -> FpvSession.get().signal().signal());
		assertTrue(signal > 0.99 && on(id, DroneEntity::jam) == 0, "nothing jams or weakens a fiber: " + signal);
		assertTrue(on(id, DroneEntity::videoChannel) == -1 && ctx.computeOnClient(mc -> VideoReceiver.transmitting(mc).isEmpty()), "nobody can watch it");
		ctx.takeScreenshot("93-fiber-osd");
		gogglesOff();
		clean();
	}

	private void usedUp() {
		giveRadio();
		UUID id = drone(Frame.FIVE);
		click(id, new ItemStack(ModItems.FIBER_SPOOL));
		onServer((level, player) -> player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		ctx.runOnClient(mc -> ClientConfig.get().failsafe = ClientConfig.FailsafeProcedure.GPS_RESCUE);
		ctx.waitTicks(10);
		gogglesOn();
		Vec3 start = at(8, 5, -14);
		takeOff(start);
		hang(start, 5);
		float before = left();
		fly(start, 100);
		ctx.waitTicks(3);
		float after = left();
		assertTrue(Math.abs(before - after - 100) < 4, "100 blocks flown take 100 blocks of fiber: " + before + " -> " + after);
		// R brings the drone back, which it doesn't fly, and in creative there's a new spool.
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(5);
		assertTrue(left() > 399, "R gives a new spool in creative: " + left());

		onServer((level, player) -> ServerConfig.get().fiberLength = 60);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		takeOff(start);
		fly(start, 40);
		ctx.runOnClient(mc -> OsdStore.get().blinkWarnings = false);
		ctx.waitTicks(2);
		ctx.takeScreenshot("93-fiber-low");
		assertTrue(left() > 5 && left() < 30, "a rule sets how long it is: " + left());
		for (int i = 0; i < 40 && left() > 0; i++) fly(start, 2);
		ctx.waitTicks(3);
		assertTrue(left() == 0 && warning() == FpvSession.Warning.NO_FIBER, "it's used up: " + left() + ", " + warning());
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().linkLost() && FpvSession.get().rescuing()), "no picture any more, and GPS Rescue flies it home");
		ctx.takeScreenshot("93-fiber-used-up");
		ctx.runOnClient(mc -> OsdStore.get().blinkWarnings = true);
		gogglesOff();
		ctx.waitTicks(40);
		onServer((level, player) -> player.getInventory().clearContent());
		click(id, ItemStack.EMPTY);
		assertTrue(!on(id, DroneEntity::onFiber) && inBag(ModItems.FIBER_SPOOL).isEmpty(), "an empty spool comes off and is gone");
		onServer((level, player) -> ServerConfig.get().fiberLength = 400);
		say("fiber: %.0f of %.0f blocks left after 100", after, before);
		clean();
	}

	private void survival() {
		giveRadio();
		UUID id = drone(Frame.FIVE);
		click(id, new ItemStack(ModItems.FIBER_SPOOL));
		command("gamemode survival @a");
		onServer((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES));
		});
		ctx.waitTicks(10);
		gogglesOn();
		Vec3 start = at(8, 5, -14);
		takeOff(start);
		hang(start, 3);
		fly(start, 60);
		ctx.waitTicks(3);
		float used = left();
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(10);
		assertTrue(Math.abs(left() - used) < 2 && used < 345, "in survival R neither gives fiber nor takes any: " + used + " -> " + left());
		gogglesOff();
		ctx.waitTicks(5);
		// What's left goes with the drone's item, and back.
		ItemStack item = server((level, player) -> {
			player.setShiftKeyDown(true);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			//? if >=26.1 {
			level.getEntity(id).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			//?} else {
			/*level.getEntity(id).interact(player, InteractionHand.MAIN_HAND);
			*///?}
			player.setShiftKeyDown(false);
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				if (player.getInventory().getItem(i).is(ModItems.DRONE)) return player.getInventory().getItem(i).copy();
			}
			return ItemStack.EMPTY;
		});
		float kept = ItemData.getOrDefault(item, ModComponents.FIBER_LEFT, 1F);
		assertTrue(Math.abs(kept * 400 - used) < 2, "the item keeps what's left: " + kept * 400);
		float back = server((level, player) -> {
			DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.copyFromStack(item);
			return d.fiberLeft();
		});
		assertTrue(Math.abs(back - used) < 2, "and so does the drone placed from it: " + back);
		onServer((level, player) -> player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
		command("gamemode creative @a");
	}
}
