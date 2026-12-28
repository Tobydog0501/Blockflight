package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import java.util.UUID;
import java.util.function.Supplier;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.radar.FinderReading;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.sound.FinderSound;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModItems;
import net.blockflight.server.DirectionFinder;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The Direction Finder: it leads to a pilot's radio, or to their mast; what it can't hear; its meter and its beeps. */
final class FinderTest extends TestSite {
	private FinderTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2700, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FinderTest(ctx, world).run();
	}

	@Override
	void test() {
		bearings();
		whatItCannotHear();
		inTheHand();
		onServer((level, player) -> ServerConfig.get().finderRange = 200);
	}

	/** A drone of the player's, and the radio for it. */
	private UUID fly(boolean fiber) {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(0, 0, -3), Frame.FIVE, true, null, null));
		if (fiber) {
			onServer((level, player) -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FIBER_SPOOL));
				//? if >=26.1 {
				level.getEntity(id).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
				//?} else {
				/*level.getEntity(id).interact(player, InteractionHand.MAIN_HAND);
				*///?}
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});
		}
		ctx.waitTicks(10);
		gogglesOn();
		return id;
	}

	/** What an enemy's finder hears from a point when it points at another. */
	private double hears(Vec3 from, Vec3 towards) {
		return server((level, player) -> DirectionFinder.loudest(level, from, towards.subtract(from), null));
	}

	/** Turns all the way round with a finder and says which way (degrees from north to the east) it was loudest. */
	private double bearing(Vec3 from) {
		return server((level, player) -> {
			double best = -1;
			double sum = 0;
			int n = 0;
			for (int a = -180; a < 180; a++) {
				double loud = DirectionFinder.loudest(level, from, new Vec3(Math.sin(Math.toRadians(a)), 0, -Math.cos(Math.toRadians(a))), null);
				if (loud > best + 1e-6) {
					best = loud;
					sum = n = 0;
				}
				if (loud > best - 1e-6) {
					sum += a;
					n++;
				}
			}
			return best <= 0 ? Double.NaN : sum / n;
		});
	}

	/** Where two bearings from two places cross: how far that's from there, on the ground. */
	private double crossing(Vec3 a, Vec3 b, Vec3 there) {
		double x = Math.toRadians(bearing(a));
		double y = Math.toRadians(bearing(b));
		double ux = Math.sin(x);
		double uz = -Math.cos(x);
		double vx = Math.sin(y);
		double vz = -Math.cos(y);
		double t = ((b.x - a.x) * vz - (b.z - a.z) * vx) / (ux * vz - uz * vx);
		return Math.hypot(a.x + ux * t - there.x, a.z + uz * t - there.z);
	}

	private void bearings() {
		Vec3 west = at(-40, 1.6, 5);
		Vec3 south = at(10, 1.6, 45);
		Vec3 pilot = at(0, 1.2, 0);
		assertTrue(hears(west, pilot) == 0, "nobody is flying yet");
		fly(false);
		double towards = hears(west, pilot);
		double beside = hears(west, west.add(0, 0, -10));
		double away = hears(west, west.add(-10, 0, 0));
		assertTrue(Math.abs(towards - 14) < 1.5, "14 dB from 40 blocks away: " + towards);
		assertTrue(beside == 0 && away == 0, "not from the side or from behind: " + beside + ", " + away);
		double near = hears(at(-6, 1.6, 0), pilot);
		assertTrue(near > 28 && near < 33, "much louder from 6 blocks away: " + near);
		double missed = crossing(west, south, pilot);
		assertTrue(missed < 1, "two bearings lead to the pilot: " + missed + " blocks beside them");

		// A wall is in the way, then an iron hut around the pilot.
		onServer((level, player) -> setBox(level, feet.offset(-12, 0, -4), feet.offset(-3, 4, 6), Blocks.STONE));
		double wall = hears(west, pilot);
		assertTrue(wall > towards - 5 && wall < towards - 2, "ten blocks of stone make it quieter: " + towards + " -> " + wall);
		onServer((level, player) -> {
			setBox(level, feet.offset(-12, 0, -4), feet.offset(-3, 4, 6), Blocks.AIR);
			setBox(level, feet.offset(-2, -1, -2), feet.offset(2, 3, 2), Blocks.IRON_BLOCK);
			setBox(level, feet.offset(-1, 0, -1), feet.offset(1, 2, 1), Blocks.AIR);
		});
		assertTrue(hears(west, pilot) == 0, "an iron hut keeps it in: " + hears(west, pilot));

		// Unless there's a mast: the finder leads there.
		BlockPos mast = feet.offset(18, 3, -12);
		put(mast, ModBlocks.ANTENNA_MAST);
		onServer((level, player) -> {
			ItemStack radio = net.blockflight.item.RadioItem.activeRadio(player).copy();
			player.getInventory().clearContent();
			clickBlock(player, radio, mast);
		});
		ctx.waitTicks(3);
		Vec3 antenna = Vec3.atCenterOf(mast);
		double overMast = hears(west, antenna);
		assertTrue(overMast > 8, "the radio sends from the mast: " + overMast);
		missed = crossing(west, south, antenna);
		assertTrue(missed < 1.5, "two bearings lead to the mast: " + missed + " blocks beside it");
		put(mast, Blocks.AIR);
		assertTrue(hears(west, antenna) == 0, "a broken one sends nothing");
		gogglesOff();
		assertTrue(hears(west, pilot) == 0, "nobody is flying any more");
		say("finder: %.1f dB from 40 blocks away, %.1f from 6, %.1f through ten blocks of stone, %.1f from the mast", towards, near, wall, overMast);
		clean();
	}

	private void whatItCannotHear() {
		Vec3 west = at(-30, 1.6, 0);
		Vec3 pilot = at(0, 1.2, 0);
		fly(true);
		assertTrue(hears(west, pilot) == 0, "a pilot on fiber sends nothing: " + hears(west, pilot));
		gogglesOff();
		clean();

		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		gogglesOn();
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind()) == FpvSession.Kind.FREECAM, "this should be a Freecam");
		assertTrue(hears(west, pilot) == 0, "nobody ever hears a Freecam");
		gogglesOff();
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);

		fly(false);
		assertTrue(hears(west, pilot) > 10, "the pilot is heard again");
		assertTrue(server((level, player) -> DirectionFinder.loudest(level, player.getEyePosition(), player.getLookAngle(), player)) == 0, "nobody's finder hears their own radio");
		onServer((level, player) -> ServerConfig.get().finderRange = 29);
		assertTrue(hears(west, pilot) == 0, "it's as far as the rule says");
		onServer((level, player) -> ServerConfig.get().finderRange = 0);
		assertTrue(hears(at(-5, 1.6, 0), pilot) == 0, "a rule switches finders off");
		onServer((level, player) -> ServerConfig.get().finderRange = 200);
		gogglesOff();
		clean();
	}

	private <T> T client(Supplier<T> what) {
		return ctx.computeOnClient(mc -> what.get());
	}

	/** Turns the player so that they look at a point, and waits for the finder to follow. */
	private double pointAt(Vec3 where) {
		onServer((level, player) -> {
			Vec3 to = where.subtract(player.getEyePosition());
			float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
			player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
		});
		ctx.waitTicks(15);
		return client(() -> FinderReading.db(1));
	}

	/** The player has the finder, somebody else flies. */
	private void inTheHand() {
		tp(feet, 180, 0);
		onServer((level, player) -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DIRECTION_FINDER)));
		ctx.waitTicks(15);
		assertTrue(client(() -> FinderReading.held() && !FinderReading.hears()) && client(FinderSound::beeping) == 0, "it's silent while nobody flies");
		ctx.takeScreenshot("95-finder-silent");
		Vec3 there = at(9, 0, -24);
		OtherPilot[] other = new OtherPilot[1];
		onServer((level, player) -> {
			setBox(level, feet.offset(5, 0, -20), feet.offset(12, 1, -19), Blocks.OAK_LEAVES);
			other[0] = OtherPilot.join(level.getServer(), "Other", there);
			UUID id = spawnDrone(level.getServer(), at(9, 0, -26), Frame.FIVE, true, null, null);
			other[0].fly((DroneEntity) level.getEntity(id));
		});
		ctx.waitTicks(10);
		Vec3 radio = there.add(0, 1.2, 0);
		double[] loud = new double[4];
		float[] beeps = new float[4];
		Vec3[] points = {radio, radio.add(-14, 0, 0), radio.add(-30, 0, 5), at(0, 1.6, 10)};
		for (int i = 0; i < 4; i++) {
			loud[i] = pointAt(points[i]);
			beeps[i] = client(FinderSound::beeping);
			ctx.takeScreenshot("95-finder-" + new String[] {"on-it", "beside", "far-off", "away"}[i]);
		}
		assertTrue(Math.abs(loud[0] - 17.8) < 2, "18 dB from 26 blocks away: " + loud[0]);
		assertTrue(loud[0] > loud[1] + 1.5 && loud[1] > loud[2] + 2 && loud[2] > loud[3], "louder the better one points at it: " + java.util.Arrays.toString(loud));
		assertTrue(beeps[0] > beeps[1] && beeps[1] > beeps[2] && beeps[0] > 0.85 && beeps[0] < 1.15, "and higher: " + java.util.Arrays.toString(beeps));
		assertTrue(client(FinderReading::mark) >= loud[3], "the mark stays behind");

		// Their team hears nothing of them, nor does a finder that's put away.
		command("team add red");
		command("team add blue");
		command("team join red @a");
		pointAt(radio);
		assertTrue(!client(FinderReading::hears), "a finder leaves its own team out");
		command("team join blue Other");
		pointAt(radio);
		assertTrue(client(FinderReading::hears), "but not another one");
		onServer((level, player) -> ServerConfig.get().finderRange = 0);
		ctx.waitTicks(10);
		assertTrue(client(FinderReading::off) && client(FinderSound::beeping) == 0, "a rule switches it off");
		ctx.takeScreenshot("95-finder-off");
		onServer((level, player) -> ServerConfig.get().finderRange = 200);
		ctx.waitTicks(10);
		assertTrue(client(FinderSound::beeping) > 0, "and on again");
		onServer((level, player) -> {
			player.setItemInHand(InteractionHand.OFF_HAND, player.getMainHandItem().copy());
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
		ctx.waitTicks(10);
		assertTrue(client(FinderSound::beeping) > 0, "it works in the other hand too");
		onServer((level, player) -> player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
		ctx.waitTicks(10);
		assertTrue(!client(FinderReading::held) && client(FinderSound::beeping) == 0, "silent once it's put away");
		onServer((level, player) -> other[0].leave());
		command("team remove red");
		command("team remove blue");
		say("finder in the hand: %.1f, %.1f, %.1f and %.1f dB, beeps at %.2f, %.2f, %.2f and %.2f", loud[0], loud[1], loud[2], loud[3], beeps[0], beeps[1], beeps[2], beeps[3]);
	}
}
