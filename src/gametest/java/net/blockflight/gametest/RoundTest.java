package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.UUID;
import net.blockflight.block.InterceptorBlock;
import net.blockflight.block.JammerBlock;
import net.blockflight.block.entity.RadarLinkedBlockEntity;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.render.OsdData;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.SignalModel;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Jamming;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** What a round with friends brought up: linking in adventure mode, why the signal is gone, two pilots on one channel, and where a drone's sound comes from. */
final class RoundTest extends TestSite {
	private RoundTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(3700, 0, 1500));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new RoundTest(ctx, world).run();
	}

	@Override
	void test() {
		step("linking", this::linking);
		step("lost", this::lost);
		step("edge", this::edge);
		step("channels", this::channels);
		step("jammers", this::jammers);
		step("sound", this::sound);
	}

	// ------------------------------------------------------------------ linking

	/** What the item in the main hand is linked to, after a click on a block with it. */
	private static BlockPos linkedBy(net.minecraft.server.level.ServerPlayer player, Item item, BlockPos clicked) {
		clickBlock(player, new ItemStack(item), clicked);
		GlobalPos to = ItemData.get(player.getMainHandItem(), item == ModItems.RADIO ? ModComponents.LINKED_ANTENNA : ModComponents.LINKED_RADAR);
		return to == null ? null : to.pos();
	}

	/** In adventure mode, where Minecraft lets no item be used on a block, as on the Frontline map. And as ever in survival. */
	private void linking() {
		BlockPos radar = feet.offset(2, 0, -3);
		BlockPos screen = radar.east(2);
		BlockPos alarm = radar.east(4);
		BlockPos loose = radar.east(6);
		BlockPos mast = radar.west(2);
		BlockPos launcher = radar.west(5);
		put(radar, ModBlocks.DRONE_RADAR);
		put(screen, ModBlocks.RADAR_SCREEN);
		put(alarm, ModBlocks.DRONE_ALARM);
		put(loose, ModBlocks.RADAR_SCREEN);
		put(mast, ModBlocks.ANTENNA_MAST);
		onServer((level, player) -> {
			level.setBlock(launcher, ModBlocks.DRONE_INTERCEPTOR.defaultBlockState(), 2);
			level.setBlock(launcher.above(), ModBlocks.DRONE_INTERCEPTOR.defaultBlockState().setValue(InterceptorBlock.HALF, DoubleBlockHalf.UPPER), 2);
			for (BlockPos p : new BlockPos[] {screen, alarm, launcher}) ((RadarLinkedBlockEntity) level.getBlockEntity(p)).setLink(GlobalPos.of(level.dimension(), radar));
		});
		for (GameType mode : new GameType[] {GameType.ADVENTURE, GameType.SURVIVAL}) {
			String problem = server((level, player) -> {
				player.setGameMode(mode);
				for (Item item : new Item[] {ModItems.RADAR_MAP, ModItems.RADAR_SCREEN, ModItems.DRONE_ALARM, ModItems.DRONE_INTERCEPTOR}) {
					if (!radar.equals(linkedBy(player, item, radar))) return item + " doesn't link to the radar";
					if (!level.getBlockState(radar.above()).isAir()) return item + " was placed on the radar";
				}
				for (BlockPos p : new BlockPos[] {screen, alarm, launcher, launcher.above()}) {
					if (!radar.equals(linkedBy(player, ModItems.RADAR_MAP, p))) return "the map doesn't take over the link of " + level.getBlockState(p);
				}
				if (linkedBy(player, ModItems.RADAR_MAP, loose) != null) return "a screen without a radar has nothing to pass on";
				if (!mast.equals(linkedBy(player, ModItems.RADIO, mast))) return "the radio doesn't link to the mast";
				clickBlock(player, new ItemStack(ModItems.INTERCEPTOR_MISSILE, 3), launcher);
				int left = player.getMainHandItem().getCount();
				int loaded = level.getBlockState(launcher).getValue(InterceptorBlock.MISSILES);
				if (left != 2 || loaded != 1) return "one of three missiles should be in the interceptor: " + left + " left, " + loaded + " loaded";
				InterceptorBlock.setMissiles(level, launcher, level.getBlockState(launcher), 0);
				// The other hand, with nothing in the main one: that's neither the radar's switch nor a missile taken out.
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				ItemStack map = new ItemStack(ModItems.RADAR_MAP);
				player.setItemInHand(InteractionHand.OFF_HAND, map);
				player.gameMode.useItemOn(player, level, map, InteractionHand.OFF_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(radar), net.minecraft.core.Direction.UP, radar, false));
				GlobalPos to = ItemData.get(player.getOffhandItem(), ModComponents.LINKED_RADAR);
				player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				if (to == null || !to.pos().equals(radar)) return "a map in the other hand doesn't link";
				// A screen still goes beside a screen.
				clickBlock(player, new ItemStack(ModItems.RADAR_SCREEN), screen);
				boolean placed = level.getBlockState(screen.above()).is(ModBlocks.RADAR_SCREEN);
				if (placed != (mode == GameType.SURVIVAL)) return "a screen on a screen should be placed in survival only: " + placed;
				level.setBlock(screen.above(), Blocks.AIR.defaultBlockState(), 3);
				// While sneaking nothing is linked.
				player.setShiftKeyDown(true);
				BlockPos sneaking = linkedBy(player, ModItems.RADAR_MAP, radar);
				player.setShiftKeyDown(false);
				return sneaking == null ? null : "sneaking shouldn't link";
			});
			assertTrue(problem == null, mode + ": " + problem);
		}
		// With the player's own hand, in adventure mode: what their own game makes of it.
		onServer((level, player) -> {
			player.setGameMode(GameType.ADVENTURE);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.RADAR_MAP));
		});
		tp(radar.south(2), 180, 45);
		ctx.waitTicks(10);
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(5);
		String said = overlay();
		assertTrue(ctx.computeOnClient(mc -> ItemData.has(mc.player.getMainHandItem(), ModComponents.LINKED_RADAR)), "a real click in adventure mode links the map");
		assertTrue(said.contains(radar.getX() + ""), "and the game says so: " + said);
		onServer((level, player) -> player.setGameMode(GameType.CREATIVE));
		clean();
	}

	// ------------------------------------------------------------------ the signal

	private UUID fly(Vec3 to, boolean fiber) {
		onServer((level, player) -> {
			player.setGameMode(GameType.CREATIVE);
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(3, 0, 0), Frame.FIVE, true, null, null));
		if (fiber) {
			onServer((level, player) -> {
				ItemStack drone = ((DroneEntity) level.getEntity(id)).droneStack();
				ItemData.set(drone, ModComponents.VTX, net.blockflight.physics.Vtx.FIBER.id);
				((DroneEntity) level.getEntity(id)).copyFromStack(drone);
			});
		}
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(to);
		hang(to, 5);
		return id;
	}

	private String reason() {
		return ctx.computeOnClient(mc -> FpvSession.get().lostReason(true));
	}

	private void lost() {
		Vec3 near = at(6, 6, 0);
		UUID id = fly(near, true);
		assertTrue(reason() == null, "a good signal, and the goggles say " + reason());
		onServer((level, player) -> ((DroneEntity) level.getEntity(id)).setFiberCut(true));
		hang(near, 8);
		assertTrue("FIBER CUT".equals(reason()), "a cut fiber: " + reason());
		ctx.takeScreenshot("12-no-signal-fiber");
		onServer((level, player) -> ((DroneEntity) level.getEntity(id)).setFiberCut(false));
		hang(near, 8);
		assertTrue(reason() == null, "whole again: " + reason());
		gogglesOff();
		clean();

		UUID radio = fly(near, false);
		onServer((level, player) -> ((DroneEntity) level.getEntity(radio)).setJam(1));
		// The server works the jamming out anew every few ticks.
		String jammed = null;
		for (int i = 0; i < 20 && jammed == null; i++) {
			onServer((level, player) -> ((DroneEntity) level.getEntity(radio)).setJam(1));
			hang(near, 1);
			jammed = reason();
		}
		assertTrue("JAMMED".equals(jammed), "jammed: " + jammed);
		hang(near, 20);
		gogglesOff();
		clean();
	}

	/** The range ends suddenly, most of all on a fiber: the OSD warns before that. */
	private void edge() {
		int range = ctx.computeOnClient(mc -> SignalModel.rangeFor(FpvSession.get().rules2().maxRange()));
		for (boolean fiber : new boolean[] {true, false}) {
			fly(at(6, 6, 0), fiber);
			assertTrue(warning() != FpvSession.Warning.RANGE_LIMIT, "no such warning near the pilot");
			hang(at(range - 20, 6, 0), 5);
			assertTrue(warning() != FpvSession.Warning.RANGE_LIMIT, "nor 20 blocks before the end, hanging there: " + warning());
			hang(at(range - 12, 6, 0), 5);
			assertTrue(warning() == FpvSession.Warning.RANGE_LIMIT, "12 blocks before it there is: " + warning());
			assertTrue("RANGE LIMIT".equals(ctx.computeOnClient(mc -> OsdData.fromSession(FpvSession.get()).warning)), "on the OSD too");
			assertTrue(reason() == null && (!fiber || ctx.computeOnClient(mc -> FpvSession.get().signal().signal()) > 0.99), "with a picture still");
			// On its way out at 20 m/s it's known earlier.
			ctx.runOnClient(mc -> {
				FpvSession.get().state().pos.set(at(range - 30, 6, 0).x, at(0, 6, 0).y, at(0, 6, 0).z);
				FpvSession.get().state().vel.set(20, 0, 0);
			});
			assertTrue(warning() == FpvSession.Warning.RANGE_LIMIT, "30 blocks before it, flying out at 20 m/s: " + warning());
			hang(at(range + 2, 6, 0), 3);
			String why = reason();
			assertTrue(why != null && why.equals("OUT OF RANGE: " + range + " M"), "past it: " + why);
			ctx.takeScreenshot("12-no-signal-range-" + (fiber ? "fiber" : "radio"));
			hang(at(6, 6, 0), 20);
			gogglesOff();
			clean();
		}
	}

	// ------------------------------------------------------------------ channels

	/** Another pilot's drone in the air, on this channel. */
	private UUID other(Vec3 where, int channel) {
		return server((level, player) -> {
			DroneEntity d = ModEntities.DRONE.create(level, EntitySpawnReason.COMMAND);
			d.installBattery(1);
			d.setPos(where);
			level.addFreshEntity(d);
			d.setPilot(new UUID(4, 2));
			d.setPilotName("Alex");
			d.setVideo(channel, 25, 120);
			return d.getUUID();
		});
	}

	private void channels() {
		int mine = ctx.computeOnClient(mc -> {
			ClientConfig.get().freeChannel = false;
			ClientConfig.get().videoChannel = 3;
			return 3;
		});
		Vec3 there = at(14, 6, 0);
		fly(there, false);
		UUID alex = other(at(4, 3, -3), mine);
		UUID second = other(at(8, 3, -3), mine + 1);
		hang(there, 50);
		assertTrue(ctx.computeOnClient(mc -> ClientConfig.get().videoChannel) == mine, "switched off, the channel stays");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().interference()) > 0.9, "Alex is nearer: nothing but static");
		assertTrue(warning() == FpvSession.Warning.CHANNEL && "R4 IS USED BY ALEX TOO".equals(ctx.computeOnClient(mc -> OsdData.fromSession(FpvSession.get()).warning)), "the OSD says who it is: " + warning());
		ctx.takeScreenshot("12-same-channel");
		ctx.runOnClient(mc -> ClientConfig.get().freeChannel = true);
		hang(there, 45);
		int now = ctx.computeOnClient(mc -> ClientConfig.get().videoChannel);
		assertTrue(now == mine + 2, "R4 and R5 are used, so it goes to R6: R" + (now + 1));
		assertTrue(overlay().contains("Alex") && overlay().contains("R6"), "and the game says so: " + overlay());
		hang(there, 15);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().interference()) == 0 && warning() != FpvSession.Warning.CHANNEL, "the picture is clean again");
		UUID drone = flown();
		assertTrue(server((level, player) -> ((DroneEntity) level.getEntity(drone)).videoChannel()) == now, "the server knows the new channel");
		onServer((level, player) -> {
			level.getEntity(alex).discard();
			level.getEntity(second).discard();
		});
		gogglesOff();
		clean();
	}

	// ------------------------------------------------------------------ jammers

	/** How far (blocks) a jammer reaches from here straight east, by what the server says for a drone there. */
	private double reaches() {
		UUID id = other(at(4, 3, 0), 1);
		double far = server((level, player) -> {
			DroneEntity d = (DroneEntity) level.getEntity(id);
			Vec3 eye = player.getEyePosition();
			double reach = 0;
			for (double x = 14; x < 70; x += 0.25) {
				d.setPos(eye.x + x, eye.y - DroneEntity.CENTER_OFFSET, eye.z);
				Jamming.update(level, d, new Jamming.Nearby());
				if (d.jam() > 0) reach = x;
			}
			d.discard();
			return reach;
		});
		return far;
	}

	/** A Handheld Jammer goes through blocks exactly as a jammer block does: each takes a share of its reach. */
	private void jammers() {
		BlockPos block = feet.offset(0, 1, 0);
		tp(feet, -90, 0);
		double[][] got = new double[2][3];
		for (int hand = 0; hand < 2; hand++) {
			boolean held = hand == 1;
			onServer((level, player) -> {
				player.getInventory().clearContent();
				if (held) {
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.HANDHELD_JAMMER));
					player.startUsingItem(InteractionHand.MAIN_HAND);
					level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
					level.setBlockAndUpdate(block.below(), Blocks.AIR.defaultBlockState());
				} else {
					level.setBlockAndUpdate(block.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
					level.setBlockAndUpdate(block, ModBlocks.DRONE_JAMMER.defaultBlockState().setValue(JammerBlock.POWERED, true));
				}
			});
			ctx.waitTicks(2);
			for (int wall = 0; wall < 3; wall++) {
				int kind = wall;
				onServer((level, player) -> {
					net.minecraft.world.level.block.Block b = kind == 0 ? Blocks.AIR : kind == 1 ? Blocks.STONE : Blocks.IRON_BLOCK;
					for (int x = 3; x < 13; x++) for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) level.setBlockAndUpdate(feet.offset(x, y, z), b.defaultBlockState());
				});
				if (held) assertTrue(server((level, player) -> net.blockflight.item.HandheldJammerItem.isJamming(player)), "it's switched on");
				got[hand][wall] = reaches();
			}
			onServer((level, player) -> {
				player.stopUsingItem();
				for (int x = 3; x < 13; x++) for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) level.setBlockAndUpdate(feet.offset(x, y, z), Blocks.AIR.defaultBlockState());
			});
		}
		onServer((level, player) -> level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState()));
		System.out.println("[blockflight-test] reach of the jammer block and the hand-held one: free, behind 10 blocks of stone, behind 10 of iron: " + java.util.Arrays.deepToString(got));
		for (double[] g : got) {
			double behind = g[1] / g[0];
			assertTrue(behind > 0.55 && behind < 0.75, "stone takes about a third: " + behind);
			assertTrue(g[2] == 0, "iron takes all of it: " + g[2]);
		}
		assertTrue(Math.abs(got[0][1] / got[0][0] - got[1][1] / got[1][0]) < 0.02, "the same share for both");
		clean();
	}

	// ------------------------------------------------------------------ sound

	private record Heard(double volume, double treble) {
	}

	/** How the player hears a drone: both loops together, and what's left of the high tones. */
	private Heard heard(int drone) {
		return ctx.computeOnClient(mc -> {
			double v = 0;
			double treble = -1;
			for (String s : DroneSounds.motorLoops((DroneEntity) mc.level.getEntity(drone))) {
				String[] p = s.split(" ");
				if (!p[1].equals("outside")) continue;
				v += Double.parseDouble(p[2]) * Double.parseDouble(p[2]);
				treble = Double.parseDouble(p[4]);
			}
			return new Heard(Math.sqrt(v), treble);
		});
	}

	/** Somebody else's drone hovers; the player stands and listens. */
	private void sound() {
		onServer((level, player) -> player.getInventory().clearContent());
		UUID id = other(at(0, 6, -5), 1);
		int drone = server((level, player) -> level.getEntity(id).getId());
		java.util.function.BiConsumer<Vec3, Integer> hover = (where, ticks) -> {
			for (int i = 0; i < ticks; i++) {
				onServer((level, player) -> ((DroneEntity) level.getEntity(id)).applyState(where.x, where.y, where.z, 0, 0, 0, new org.joml.Quaterniond(), 0.5F, true));
				ctx.waitTicks(1);
			}
		};
		tp(feet, 180, 0);
		hover.accept(at(0, 1.6, -5), 40);
		Heard near = heard(drone);
		hover.accept(at(0, 1.6, -25), 40);
		Heard far = heard(drone);
		say("5 blocks ahead %s, 25 blocks ahead %s", near, far);
		double db = 20 * Math.log10(far.volume() * (1 - 25 / 64.0) / (near.volume() * (1 - 5 / 64.0)));
		assertTrue(near.treble() > 0.99 && far.treble() > 0.99, "straight ahead nothing is taken off");
		assertTrue(db < -8 && db > -11, "25 blocks against 5: " + db + " dB");
		tp(feet, 0, 0);
		hover.accept(at(0, 1.6, -25), 40);
		Heard behind = heard(drone);
		assertTrue(behind.treble() < 0.15 && behind.volume() > 0.7 * far.volume() && behind.volume() < 0.9 * far.volume(), "behind the player it's much duller and a little quieter: " + behind);
		tp(feet, 180, 0);
		onServer((level, player) -> setBoxOfStone(level, feet.offset(-12, 0, -10), feet.offset(12, 12, -10)));
		hover.accept(at(0, 1.6, -25), 40);
		Heard wall = heard(drone);
		assertTrue(wall.treble() < 0.2 && wall.volume() < 0.65 * far.volume(), "behind a wall it's both: " + wall + " against " + far);
		onServer((level, player) -> FpvClientGameTest.setBox(level, feet.offset(-12, 0, -10), feet.offset(12, 12, -10), Blocks.OAK_LEAVES));
		hover.accept(at(0, 1.6, -25), 40);
		Heard leaves = heard(drone);
		assertTrue(leaves.treble() > 0.99, "leaves don't matter: " + leaves);
		assertTrue(filterOf(drone) > 0.98, "the sound engine has it");
		tp(feet, 0, 0);
		hover.accept(at(0, 1.6, -25), 40);
		assertTrue(filterOf(drone) < 0.4, "the filter is on in OpenAL itself: " + filterOf(drone));
		onServer((level, player) -> level.getEntity(id).discard());
		clean();
	}

	private static void setBoxOfStone(net.minecraft.server.level.ServerLevel level, BlockPos a, BlockPos b) {
		FpvClientGameTest.setBox(level, a, b, Blocks.STONE);
	}

	/** What the sound engine was last told for this drone's loops. */
	private double filterOf(int drone) {
		return ctx.computeOnClient(mc -> DroneSounds.filtered((DroneEntity) mc.level.getEntity(drone)));
	}
}
