package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.util.Locale;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import net.blockflight.block.InterceptorBlock;
import net.blockflight.block.entity.InterceptorBlockEntity;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.radar.RadarTracks;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Drone Interceptor with its missiles, and the Drone Radar's switch: placing, linking, loading by hand, hopper and dropper, breaking;
 * friends spared, the 2 seconds before a shot and the one after it, getting away behind a wall, a button's single shot, the radar's own
 * signal, blocked tubes, two interceptors on one radar, the server rules, armed warheads, and Freecam.
 */
final class InterceptorTest {
	private final ClientGameTestContext ctx;
	private final TestSingleplayerContext world;
	private final BlockPos feet = new BlockPos(900, 0, 700);
	private final BlockPos radar = feet.offset(-1, 0, -6);
	/** The interceptor, another one that the radar's own signal reaches, and a place to try things. */
	private final BlockPos post = feet.offset(4, 0, -5);
	private final BlockPos beside = radar.west();
	private final BlockPos spare = feet.offset(-6, 0, -3);

	private InterceptorTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		this.ctx = ctx;
		this.world = world;
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new InterceptorTest(ctx, world).run();
	}

	private void run() {
		double[] back = server((level, player) -> new double[] {player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()});
		// A clean site: a stone floor with nothing above it, the player looking north.
		tp(feet.getX() + 0.5, 0, feet.getZ() + 0.5, 180, 0);
		ctx.waitTicks(60);
		server((level, player) -> {
			setBox(level, feet.offset(-20, 0, -24), feet.offset(20, 16, 6), Blocks.AIR);
			setBox(level, feet.offset(-20, -1, -24), feet.offset(20, -1, 6), Blocks.STONE);
			return null;
		});
		tp(feet.getX() + 0.5, 0, feet.getZ() + 0.5, 180, 0);
		ctx.waitTicks(20);
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.LINE_OF_SIGHT);

		sounds();
		placing();
		loading();
		breaking();
		theSwitch();
		friendsAreSpared();
		aFoeIsShotDown();
		hidingInTime();
		aButtonsShot();
		aButtonsShotWaits();
		theRadarsOwnSignal();
		blockedThenOneMissileForTwo();
		theRules();
		armedWarhead();
		freecam();

		ServerConfig cfg = ServerConfig.get();
		assertTrue(cfg.interceptorRange == 160 && cfg.interceptorDelaySeconds == 2, "the test should leave the rules as they were");
		assertTrue(shots(post) == 0 && shots(beside) == 0, "no shot is left under way");
		server((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			for (DroneEntity d : DroneEntity.ownedBy(level, player.getUUID())) d.discard();
			setBox(level, feet.offset(-20, 0, -24), feet.offset(20, 16, 6), Blocks.AIR);
			return null;
		});
		world.getServer().runCommand("kill @e[type=item]");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		tp(back[0], back[1], back[2], back[3], back[4]);
		ctx.waitTicks(40);
	}

	// ------------------------------------------------------------------ helpers

	private <T> T server(BiFunction<ServerLevel, ServerPlayer, T> what) {
		return world.getServer().computeOnServer(srv -> what.apply(srv.overworld(), srv.getPlayerList().getPlayers().get(0)));
	}

	private void tp(double x, double y, double z, double yaw, double pitch) {
		world.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private void put(BlockPos pos, Block block) {
		server((level, player) -> level.setBlock(pos, block.defaultBlockState(), 3));
	}

	/** A redstone block beside the interceptor's upper half, or none. */
	private void power(BlockPos pos, boolean on) {
		put(pos.above().east(), on ? Blocks.REDSTONE_BLOCK : Blocks.AIR);
	}

	private static RadarBlockEntity radarAt(ServerLevel level, BlockPos pos) {
		return (RadarBlockEntity) level.getBlockEntity(pos);
	}

	/** How many missiles are in the interceptor, which both halves have to agree on. */
	private int missiles(BlockPos pos) {
		return server((level, player) -> {
			BlockState lower = level.getBlockState(pos);
			BlockState upper = level.getBlockState(pos.above());
			assertTrue(lower.is(ModBlocks.DRONE_INTERCEPTOR) && upper.is(ModBlocks.DRONE_INTERCEPTOR), "an interceptor should be at " + pos + ": " + lower + ", " + upper);
			assertTrue(lower.setValue(InterceptorBlock.HALF, DoubleBlockHalf.UPPER) == upper, "its halves should agree: " + lower + ", " + upper);
			return lower.getValue(InterceptorBlock.MISSILES);
		});
	}

	private void setMissiles(BlockPos pos, int missiles) {
		server((level, player) -> {
			InterceptorBlock.setMissiles(level, pos, level.getBlockState(pos), missiles);
			return null;
		});
	}

	private int shots(BlockPos pos) {
		return server((level, player) -> level.getBlockEntity(pos) instanceof InterceptorBlockEntity be ? be.shots() : 0);
	}

	/** For how many ticks the radar has had the enemy it sees now on its scope, 0 without one. (The last drone, shot down, stays on it for 2 seconds.) */
	private int tracked() {
		return server((level, player) -> radarAt(level, radar).enemies().stream().filter(RadarTracks.Enemy::seen).mapToInt(RadarTracks.Enemy::tracked).max().orElse(0));
	}

	/** Places an interceptor linked to the radar, as a player does: right-click the radar with it, then the floor. */
	private void place(BlockPos pos) {
		server((level, player) -> {
			clickBlock(player, new ItemStack(ModItems.DRONE_INTERCEPTOR), radar);
			clickBlock(player, player.getMainHandItem(), pos.below());
			return null;
		});
	}

	/** Takes off with a plain 5" of the player's. */
	private UUID fly() {
		FpvClientGameTest.enterQuickDeploy(ctx);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		hang(2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "the drone should be flying");
		return ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
	}

	/** Keeps the drone hanging in the radar's view. */
	private void hang(int ticks) {
		FpvClientGameTest.hang(ctx, radar.getX() + 9.5, radar.getY() + 8, radar.getZ() - 6.5, ticks);
	}

	/** The same until something is so. How many ticks that took; fails after {@code most}. */
	private int hangUntil(String what, BooleanSupplier done, int most) {
		for (int i = 0; i <= most; i++) {
			if (done.getAsBoolean()) return i;
			hang(1);
		}
		throw new AssertionError("within " + most + " ticks: " + what);
	}

	private boolean gone(UUID drone) {
		return server((level, player) -> level.getEntity(drone) == null);
	}

	/** The drone is shot down now, and its pilot back in their body. Returns how many ticks that took. */
	private int waitForTheBlast(UUID drone) {
		int ticks = hangUntil("the drone should be shot down", () -> gone(drone), 40);
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		ctx.waitTicks(3);
		return ticks;
	}

	private void wall(Block block) {
		server((level, player) -> {
			setBox(level, radar.offset(4, 0, -9), radar.offset(4, 9, 2), block);
			return null;
		});
	}

	private int dropped(BlockPos around, Item item) {
		return server((level, player) -> level.getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(4), e -> e.getItem().is(item)).stream()
			.mapToInt(e -> e.getItem().getCount()).sum());
	}

	/** Both sounds load from assets/blockflight/sounds.json with their own files, and carry as far as the server sends them. */
	private void sounds() {
		for (var event : new net.minecraft.sounds.SoundEvent[] {InterceptorBlockEntity.LAUNCH, InterceptorBlockEntity.INCOMING}) {
			String problem = ctx.computeOnClient(mc -> {
				var sounds = mc.getSoundManager().getSoundEvent(event.location());
				if (sounds == null) return "no such sound event";
				var sound = sounds.getSound(net.minecraft.util.RandomSource.create(1));
				String file = event.location().toString().replace('.', '_');
				if (!sound.getLocation().toString().equals(file)) return "it plays " + sound.getLocation();
				//? if >=26.1 {
				int range = (int) sound.getAttenuationDistance(0F);
				//?} else {
				/*int range = sound.getAttenuationDistance();
				*///?}
				return range == event.getRange(1F) ? null : "it carries " + range + " blocks, the server sends it " + event.getRange(1F);
			});
			assertTrue(problem == null, event.location() + ": " + problem);
		}
	}

	// ------------------------------------------------------------------ the block

	private void placing() {
		String problem = server((level, player) -> {
			// Placed by the player: their radar, and their drones are its friends.
			clickBlock(player, new ItemStack(ModItems.DRONE_RADAR), radar.below());
			clickBlock(player, new ItemStack(ModItems.DRONE_INTERCEPTOR), radar);
			if (!level.getBlockState(radar.above()).isAir()) return "it should be linked, not placed on the radar";
			clickBlock(player, player.getMainHandItem(), post.below());
			BlockState lower = level.getBlockState(post);
			BlockState upper = level.getBlockState(post.above());
			if (!lower.is(ModBlocks.DRONE_INTERCEPTOR) || lower.getValue(InterceptorBlock.FACING) != Direction.NORTH) return "it should face the way the player looks: " + lower;
			if (!upper.is(ModBlocks.DRONE_INTERCEPTOR) || upper.getValue(InterceptorBlock.HALF) != DoubleBlockHalf.UPPER) return "it should have an upper half: " + upper;
			if (!(level.getBlockEntity(post) instanceof InterceptorBlockEntity be)) return "its lower half should have a block entity";
			if (be.link() == null || !be.link().pos().equals(radar)) return "it should keep the link, got " + be.link();
			if (!player.getUUID().equals(be.owner())) return "it should be the player's, got " + be.owner();
			if (level.getBlockEntity(post.above()) != null) return "its upper half shouldn't have a block entity";
			// No room for the upper half.
			level.setBlock(spare.above(), Blocks.STONE.defaultBlockState(), 3);
			clickBlock(player, new ItemStack(ModItems.DRONE_INTERCEPTOR), spare.below());
			if (!level.getBlockState(spare).isAir() || !level.getBlockState(spare.above()).is(Blocks.STONE)) return "it needs two blocks of room";
			level.setBlock(spare.above(), Blocks.AIR.defaultBlockState(), 3);
			return null;
		});
		assertTrue(problem == null, problem);
	}

	private void loading() {
		String problem = server((level, player) -> {
			clickBlock(player, new ItemStack(ModItems.INTERCEPTOR_MISSILE, 8), post);
			clickBlock(player, player.getMainHandItem(), post.above());
			if (player.getMainHandItem().getCount() != 8) return "loading takes no missiles from a creative player";
			player.setGameMode(GameType.SURVIVAL);
			clickBlock(player, player.getMainHandItem(), post);
			int left = player.getMainHandItem().getCount();
			player.getInventory().clearContent();
			clickBlock(player, ItemStack.EMPTY, post.above());
			int back = player.getInventory().countItem(ModItems.INTERCEPTOR_MISSILE);
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.INTERCEPTOR_MISSILE));
			clickBlock(player, ItemStack.EMPTY, post);
			player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			player.setGameMode(GameType.CREATIVE);
			if (player.getInventory().countItem(ModItems.INTERCEPTOR_MISSILE) != 0) return "with missiles in the other hand, that hand loads";
			return left != 7 ? "loading should use up a missile, left " + left : back != 1 ? "an empty hand should take one out, got " + back : null;
		});
		assertTrue(problem == null, problem);
		assertTrue(missiles(post) == 2, "three in and one out: " + missiles(post));

		// A hopper on top: the two empty tubes, and nothing that isn't a missile.
		BlockPos hopper = post.above(2);
		put(hopper, Blocks.HOPPER);
		server((level, player) -> {
			BaseContainerBlockEntity be = (BaseContainerBlockEntity) level.getBlockEntity(hopper);
			be.setItem(0, new ItemStack(Items.STONE, 2));
			be.setItem(1, new ItemStack(ModItems.INTERCEPTOR_MISSILE, 5));
			return null;
		});
		ctx.waitTicks(50);
		int[] left = server((level, player) -> {
			BaseContainerBlockEntity be = (BaseContainerBlockEntity) level.getBlockEntity(hopper);
			int[] n = {be.getItem(0).getCount(), be.getItem(1).getCount()};
			be.clearContent();
			return n;
		});
		put(hopper, Blocks.AIR);
		assertTrue(missiles(post) == 4 && left[0] == 2 && left[1] == 3, "a hopper fills it: " + missiles(post) + " in it, " + left[0] + " stone and " + left[1] + " missiles left");
		int full = server((level, player) -> {
			player.setGameMode(GameType.SURVIVAL);
			clickBlock(player, new ItemStack(ModItems.INTERCEPTOR_MISSILE, 8), post);
			int n = player.getMainHandItem().getCount();
			player.setGameMode(GameType.CREATIVE);
			return n;
		});
		assertTrue(full == 8 && missiles(post) == 4, "a full one takes no more");
		ctx.takeScreenshot("65-interceptor-loaded");

		// A dropper beside it.
		setMissiles(post, 1);
		BlockPos dropper = post.east();
		server((level, player) -> {
			level.setBlock(dropper, Blocks.DROPPER.defaultBlockState().setValue(DropperBlock.FACING, Direction.WEST), 3);
			((BaseContainerBlockEntity) level.getBlockEntity(dropper)).setItem(0, new ItemStack(ModItems.INTERCEPTOR_MISSILE, 2));
			level.setBlock(dropper.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
			return null;
		});
		ctx.waitTicks(10);
		assertTrue(missiles(post) == 2, "a dropper loads one: " + missiles(post));
		put(dropper.east(), Blocks.AIR);
		put(dropper, Blocks.AIR);
		world.getServer().runCommand("kill @e[type=item]");
	}

	private void breaking() {
		// How it's broken, which half, and how many of the block should drop.
		record Way(String name, GameType mode, ItemStack tool, boolean upper, int blocks) {
		}
		for (Way way : new Way[] {new Way("with a pickaxe, the lower half", GameType.SURVIVAL, new ItemStack(Items.IRON_PICKAXE), false, 1),
			new Way("with a pickaxe, the upper half", GameType.SURVIVAL, new ItemStack(Items.IRON_PICKAXE), true, 1),
			new Way("by hand, the lower half", GameType.SURVIVAL, ItemStack.EMPTY, false, 0),
			new Way("by hand, the upper half", GameType.SURVIVAL, ItemStack.EMPTY, true, 0),
			new Way("in creative, the upper half", GameType.CREATIVE, ItemStack.EMPTY, true, 0)}) {
			place(spare);
			setMissiles(spare, 3);
			server((level, player) -> {
				player.setGameMode(way.mode);
				player.setItemInHand(InteractionHand.MAIN_HAND, way.tool.copy());
				player.gameMode.destroyBlock(way.upper ? spare.above() : spare);
				player.setGameMode(GameType.CREATIVE);
				return null;
			});
			ctx.waitTicks(1);
			boolean air = server((level, player) -> level.getBlockState(spare).isAir() && level.getBlockState(spare.above()).isAir());
			int blocks = dropped(spare, ModItems.DRONE_INTERCEPTOR);
			int missiles = dropped(spare, ModItems.INTERCEPTOR_MISSILE);
			assertTrue(air, "broken " + way.name + ": both halves should be gone");
			assertTrue(blocks == way.blocks && missiles == 3, "broken " + way.name + ": dropped " + blocks + " interceptors and " + missiles + " missiles");
			world.getServer().runCommand("kill @e[type=item]");
		}
	}

	// ------------------------------------------------------------------ the radar's switch

	private void theSwitch() {
		String problem = server((level, player) -> {
			RadarBlockEntity r = radarAt(level, radar);
			if (r.everyoneIsEnemy()) return "a new radar's friends are its owner's drones";
			clickBlock(player, ItemStack.EMPTY, radar);
			if (!r.everyoneIsEnemy()) return "an empty hand should switch it";
			clickBlock(player, ItemStack.EMPTY, radar);
			if (r.everyoneIsEnemy()) return "and back";
			// Something in the other hand to link: that's linked, as before.
			player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.RADAR_MAP));
			clickBlock(player, ItemStack.EMPTY, radar);
			player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			if (r.everyoneIsEnemy()) return "a map in the other hand is about to be linked, not a click on the switch";
			// Something in the hand to place against it.
			clickBlock(player, new ItemStack(Items.TORCH), radar);
			if (r.everyoneIsEnemy()) return "an item in the hand shouldn't switch it";
			level.setBlock(radar.above(), Blocks.AIR.defaultBlockState(), 3);
			r.setOwner(new UUID(1, 2));
			clickBlock(player, ItemStack.EMPTY, radar);
			boolean switched = r.everyoneIsEnemy();
			r.setOwner(player.getUUID());
			return switched ? "only its owner can switch it" : null;
		});
		assertTrue(problem == null, problem);
	}

	// ------------------------------------------------------------------ shooting

	private void friendsAreSpared() {
		setMissiles(post, 4);
		power(post, true);
		UUID drone = fly();
		hang(90);
		boolean shown = server((level, player) -> radarAt(level, radar).contacts().size() == 1 && radarAt(level, radar).contacts().get(0).friend());
		assertTrue(shown && missiles(post) == 4 && !gone(drone), "the owner's drone is a friend");
		// From now on every drone is an enemy; one that's already on the scope gets its 2 seconds too.
		server((level, player) -> {
			clickBlock(player, ItemStack.EMPTY, radar);
			return null;
		});
		hang(2);
		assertTrue(tracked() > 0 && tracked() < 5, "it has only just become an enemy: " + tracked());
		assertTrue(missiles(post) == 4, "no shot at once");
	}

	private void aFoeIsShotDown() {
		UUID drone = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		hangUntil("a shot", () -> missiles(post) == 3, 60);
		int after = tracked();
		assertTrue(shots(post) == 1 && !gone(drone), "the shot is under way");
		hang(8);
		ctx.takeScreenshot("65b-interceptor-shot");
		int blast = 8 + waitForTheBlast(drone);
		ctx.takeScreenshot("65c-interceptor-blast");
		System.out.println("[blockflight-test] interceptor: shot after " + after + " ticks on the scope, drone gone " + blast + " ticks later");
		assertTrue(after >= 40 && after <= 43, "the shot comes 2 seconds after the radar found it, got " + after + " ticks");
		assertTrue(blast >= 18 && blast <= 23, "the drone blows up a second later, got " + blast + " ticks");
		assertTrue(missiles(post) == 3, "one missile is enough");
		assertTrue(dropped(radar.offset(9, 0, -7), ModItems.DRONE) == 0, "it's wrecked, not dropped as an item");
		assertTrue(dropped(post, ModItems.INTERCEPTOR_MISSILE) == 0, "a shot uses the missile up, it doesn't fall out");
		for (String end : new String[] {"", "_detonated", "_released"}) {
			String key = "message.blockflight.intercepted" + end;
			assertTrue(ctx.computeOnClient(mc -> !Component.translatable(key).getString().equals(key)), "no text for " + key);
		}
	}

	private void hidingInTime() {
		UUID drone = fly();
		hangUntil("a shot", () -> missiles(post) == 2, 100);
		wall(Blocks.STONE);
		hang(35);
		assertTrue(!gone(drone), "out of the radar's view in time: it gets away");
		assertTrue(missiles(post) == 2 && shots(post) == 0, "that missile is wasted, and nothing is shot at what the radar doesn't see: " + missiles(post) + " left");
		hang(15);
		assertTrue(server((level, player) -> radarAt(level, radar).enemies().isEmpty()), "the track is gone after 2 seconds");
		wall(Blocks.AIR);
		// It's still on, so it goes on once the radar has found the drone again.
		hangUntil("another shot", () -> missiles(post) == 1, 100);
		waitForTheBlast(drone);
		power(post, false);
	}

	private void aButtonsShot() {
		setMissiles(post, 4);
		UUID drone = fly();
		hangUntil("an enemy on the scope for more than 2 seconds", () -> tracked() > 50, 120);
		assertTrue(missiles(post) == 4, "switched off it doesn't shoot");
		power(post, true);
		hang(4);
		assertTrue(missiles(post) == 3, "a button's shot comes at once");
		hang(6);
		power(post, false);
		waitForTheBlast(drone);
		ctx.waitTicks(20);
		assertTrue(missiles(post) == 3, "one shot for a button");
	}

	private void aButtonsShotWaits() {
		UUID drone = fly();
		hangUntil("an enemy on the scope", () -> tracked() > 0, 60);
		power(post, true);
		hang(10);
		power(post, false);
		hang(15);
		assertTrue(missiles(post) == 3, "pressed too early: the shot waits");
		hangUntil("the shot", () -> missiles(post) == 2, 25);
		int after = tracked();
		assertTrue(after >= 40 && after <= 43, "it comes when the 2 seconds are up, got " + after + " ticks");
		waitForTheBlast(drone);
	}

	private void theRadarsOwnSignal() {
		place(beside);
		setMissiles(beside, 2);
		UUID drone = fly();
		hangUntil("the radar should switch it on", () -> missiles(beside) == 1, 100);
		int after = tracked();
		assertTrue(after >= 40 && after <= 43, "with the radar's signal it shoots after 2 seconds too, got " + after + " ticks");
		waitForTheBlast(drone);
		assertTrue(missiles(post) == 2, "the one that's off stays out of it");
	}

	private void blockedThenOneMissileForTwo() {
		setMissiles(post, 2);
		setMissiles(beside, 0);
		put(post.above().north(), Blocks.STONE);
		power(post, true);
		UUID drone = fly();
		hangUntil("an enemy on the scope for more than 2 seconds", () -> tracked() > 60, 120);
		assertTrue(missiles(post) == 2, "it doesn't shoot at what's right in front of its tubes");
		setMissiles(beside, 2);
		put(post.above().north(), Blocks.AIR);
		waitForTheBlast(drone);
		ctx.waitTicks(20);
		assertTrue(missiles(post) + missiles(beside) == 3, "two interceptors on a radar shoot at an enemy one at a time: " + missiles(post) + " + " + missiles(beside) + " left");
		put(beside, Blocks.AIR);
	}

	private void theRules() {
		ServerConfig cfg = ServerConfig.get();
		setMissiles(post, 4);
		server((level, player) -> cfg.interceptorRange = 0);
		UUID drone = fly();
		hangUntil("an enemy on the scope for more than 2 seconds", () -> tracked() > 60, 120);
		assertTrue(missiles(post) == 4, "range 0 is off");
		server((level, player) -> cfg.interceptorRange = 8);
		hang(10);
		assertTrue(missiles(post) == 4, "the drone is out of range");
		float power = cfg.kamikazeMaxExplosionPower;
		server((level, player) -> {
			cfg.interceptorRange = 160;
			cfg.interceptorDelaySeconds = 6;
			cfg.kamikazeMaxExplosionPower = 0;
			return null;
		});
		hangUntil("a shot", () -> missiles(post) == 3, 80);
		int after = tracked();
		assertTrue(after >= 120 && after <= 123, "the delay is the rule's 6 seconds, got " + after + " ticks");
		waitForTheBlast(drone); // with blasts off it's wrecked all the same
		server((level, player) -> {
			cfg.interceptorDelaySeconds = 2;
			cfg.kamikazeMaxExplosionPower = power;
			return null;
		});
		power(post, false);
	}

	/** An armed warhead goes off too: 3 TNT digs into dirt 2.5 blocks away, which the interceptor's own blast doesn't. */
	private void armedWarhead() {
		for (boolean armed : new boolean[] {false, true}) {
			int[] dirt = server((level, player) -> {
				Vec3 at = new Vec3(spare.getX() + 0.5, spare.getY() + 6, spare.getZ() + 0.5);
				BlockPos pad = BlockPos.containing(at.x, at.y - 3, at.z);
				setBox(level, pad.offset(-1, 0, -1), pad.offset(1, 0, 1), Blocks.DIRT);
				DroneEntity d = (DroneEntity) level.getEntity(FpvClientGameTest.spawnDrone(level.getServer(), at, Frame.FIVE, true, Warhead.of(WarheadType.HE, 3), null));
				d.setPilot(player.getUUID());
				d.setPayloadArmed(armed);
				int before = count(level, pad);
				d.intercept(level, player);
				int after = count(level, pad);
				setBox(level, pad.offset(-1, 0, -1), pad.offset(1, 0, 1), Blocks.AIR);
				return new int[] {before, after, d.isRemoved() ? 1 : 0};
			});
			System.out.println("[blockflight-test] interceptor: " + (armed ? "armed" : "safe") + " warhead, dirt " + dirt[0] + " -> " + dirt[1]);
			assertTrue(dirt[2] == 1, "a pilot's own interceptor shoots their drone down too");
			assertTrue(armed ? dirt[1] < dirt[0] : dirt[1] == dirt[0], (armed ? "an armed" : "a safe") + " warhead: dirt " + dirt[0] + " -> " + dirt[1]);
		}
		world.getServer().runCommand("kill @e[type=item]");
	}

	private static int count(ServerLevel level, BlockPos pad) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(pad.offset(-1, 0, -1), pad.offset(1, 0, 1))) {
			if (level.getBlockState(p).is(Blocks.DIRT)) n++;
		}
		return n;
	}

	private void freecam() {
		power(post, true);
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active() && FpvSession.get().kind() == FpvSession.Kind.FREECAM, 40);
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		hang(80);
		assertTrue(tracked() == 0 && missiles(post) == 3, "Freecam is a camera: nothing shoots at it");
		FpvClientGameTest.exitGoggles(ctx);
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
		power(post, false);
	}
}
