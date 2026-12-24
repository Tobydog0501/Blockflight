package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.util.List;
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
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.ServerRulesScreen;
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
import net.minecraft.client.gui.components.AbstractWidget;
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
 * friends and their scoreboard team spared, the 2 seconds before a shot, and after it a time that depends on how far away the drone is, getting away behind a wall
 * or out of range, a button's single shot, the radar's own signal, blocked tubes, two interceptors on one radar, the server rules, armed
 * warheads, and Freecam.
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
	/** How many blocks farther north than usual the drone hangs. Usually it's 11 blocks from the interceptor's tubes. */
	private double away;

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
		teamsAreSpared();
		friendsAreSpared();
		aFoeIsShotDown();
		hidingInTime();
		fartherTakesLonger();
		theTimeFollowsTheDistance();
		outOfRangeGetsAway();
		theCounters();
		aButtonsShot();
		aButtonsShotWaits();
		theRadarsOwnSignal();
		blockedThenOneMissileForTwo();
		theRules();
		theRulesOnTheScreen();
		armedWarhead();
		freecam();

		ServerConfig cfg = ServerConfig.get();
		assertTrue(cfg.interceptorRange == 160 && cfg.interceptorDelaySeconds == 2 && cfg.interceptorSpeedKmh == 180, "the test should leave the rules as they were");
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

	private void command(String command) {
		world.getServer().runCommand(command);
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

	/** Whether a shot of the interceptor is in its last second, with the whoosh. */
	private boolean whoosh() {
		return server((level, player) -> ((InterceptorBlockEntity) level.getBlockEntity(post)).lastSeconds() > 0);
	}

	/** How many missiles the interceptor has shot, and how many drones it has shot down. */
	private String counted() {
		return server((level, player) -> {
			InterceptorBlockEntity be = (InterceptorBlockEntity) level.getBlockEntity(post);
			return be.fired() + " fired, " + be.hits() + " hits";
		});
	}

	private void missileSpeed(int kmh) {
		server((level, player) -> ServerConfig.get().interceptorSpeedKmh = kmh);
	}

	/** How long a shot at the drone where it hangs now should take. */
	private int shotTicks() {
		double distance = hangsAt().distanceTo(Vec3.atCenterOf(post.above()));
		return server((level, player) -> Math.max(InterceptorBlockEntity.SHORTEST_TICKS, ServerConfig.get().interceptorTicks(distance)));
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

	private Vec3 hangsAt() {
		return new Vec3(radar.getX() + 9.5, radar.getY() + 8, radar.getZ() - 6.5 - away);
	}

	/** Keeps the drone hanging in the radar's view. */
	private void hang(int ticks) {
		Vec3 at = hangsAt();
		FpvClientGameTest.hang(ctx, at.x, at.y, at.z, ticks);
	}

	/** Takes it there, 3 blocks each tick. How many ticks that took. */
	private int moveTo(double blocks) {
		int ticks = 0;
		while (away != blocks) {
			away += Math.max(-3, Math.min(3, blocks - away));
			hang(1);
			ticks++;
		}
		return ticks;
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
		int ticks = hangUntil("the drone should be shot down", () -> gone(drone), 100);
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

	/** A radar of someone who isn't online: it remembers their name, and by that their scoreboard team. */
	private void teamsAreSpared() {
		String me = server((level, player) -> player.getScoreboardName());
		String saved = server((level, player) -> radarAt(level, radar).saveWithoutMetadata(level.registryAccess()).getStringOr("owner_name", "nothing"));
		assertTrue(saved.equals(me), "the radar should save its owner's name, " + me + ", it saves " + saved);
		String at = "data merge block " + radar.getX() + " " + radar.getY() + " " + radar.getZ() + " ";
		command(at + "{owner:[I;0,1,0,2],owner_name:\"Friend\"}");
		command("team add bf_red");
		command("team add bf_blue");
		command("team join bf_red Friend");
		command("team join bf_red " + me);
		setMissiles(post, 4);
		power(post, true);
		UUID drone = fly();
		hang(90);
		boolean friend = server((level, player) -> radarAt(level, radar).contacts().size() == 1 && radarAt(level, radar).contacts().get(0).friend());
		assertTrue(friend && tracked() == 0 && missiles(post) == 4 && !gone(drone), "the drone of someone in its owner's team is a friend");
		power(post, false);
		// Each time: what changes, and whether the drone is an enemy then.
		Object[][] steps = {{"team leave " + me, true}, {"team join bf_red " + me, false}, {"team join bf_blue " + me, true}, {"team join bf_red " + me, false},
			{at + "{everyone_is_enemy:1b}", true}, {at + "{everyone_is_enemy:0b}", false}, {"team leave Friend", true}};
		for (Object[] step : steps) {
			command((String) step[0]);
			hang(3);
			assertTrue(tracked() > 0 == (boolean) step[1], "after \"" + step[0] + "\" the drone should be " + ((boolean) step[1] ? "an enemy" : "a friend"));
		}
		FpvClientGameTest.exitGoggles(ctx);
		command("team remove bf_red");
		command("team remove bf_blue");
		server((level, player) -> {
			radarAt(level, radar).setOwner(player.getUUID());
			return null;
		});
		ctx.waitTicks(60); // off the scope again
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

	/** Close to it: the shortest shot there is. */
	private void aFoeIsShotDown() {
		UUID drone = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		hangUntil("a shot", () -> missiles(post) == 3, 60);
		int after = tracked();
		assertTrue(shots(post) == 1 && whoosh() && !gone(drone), "the shot is under way, and its whoosh starts with it");
		int blast = waitForTheBlast(drone);
		ctx.takeScreenshot("65c-interceptor-blast");
		System.out.println("[blockflight-test] interceptor: shot after " + after + " ticks on the scope, drone gone " + blast + " ticks later");
		assertTrue(after >= 40 && after <= 43, "the shot comes 2 seconds after the radar found it, got " + after + " ticks");
		assertTrue(shotTicks() == InterceptorBlockEntity.SHORTEST_TICKS, "11 blocks away is close, got " + shotTicks());
		takesAsLongAsItShould("close to it", blast);
		assertTrue(missiles(post) == 3, "one missile is enough");
		assertTrue(counted().equals("1 fired, 1 hits"), "it counts them: " + counted());
		assertTrue(dropped(radar.offset(9, 0, -7), ModItems.DRONE) == 0, "it's wrecked, not dropped as an item");
		assertTrue(dropped(post, ModItems.INTERCEPTOR_MISSILE) == 0, "a shot uses the missile up, it doesn't fall out");
		for (String end : new String[] {"", "_detonated", "_released"}) {
			String key = "message.blockflight.intercepted" + end;
			assertTrue(ctx.computeOnClient(mc -> !Component.translatable(key).getString().equals(key)), "no text for " + key);
		}
	}

	private void takesAsLongAsItShould(String where, int blast) {
		int due = shotTicks();
		assertTrue(blast >= due - 2 && blast <= due + 3, where + " the drone should blow up " + due + " ticks after the shot, got " + blast);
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
		assertTrue(counted().equals("3 fired, 2 hits"), "a wasted one is no hit: " + counted());
		power(post, false);
	}

	/** The next shot at a drone that hangs this many blocks farther north. */
	private UUID shotAt(double blocks) {
		away = blocks;
		setMissiles(post, 4);
		power(post, true);
		UUID drone = fly();
		hangUntil("a shot", () -> missiles(post) == 3, 120);
		return drone;
	}

	private void fartherTakesLonger() {
		int[] took = new int[2];
		missileSpeed(90);
		for (int i = 0; i < 2; i++) {
			UUID drone = shotAt(i == 0 ? 13 : 39); // 22 and 48 blocks from the tubes
			if (i == 1) {
				assertTrue(!whoosh(), "a longer shot has no whoosh yet");
				took[i] = hangUntil("the whoosh", this::whoosh, 100);
				ctx.takeScreenshot("65b-interceptor-shot");
			}
			int last = waitForTheBlast(drone);
			took[i] += last;
			System.out.println("[blockflight-test] interceptor: " + (int) hangsAt().distanceTo(Vec3.atCenterOf(post.above())) + " blocks away, drone gone " + took[i] + " ticks after the shot, "
				+ last + " of them with the whoosh");
			takesAsLongAsItShould((int) away + " blocks farther away", took[i]);
			if (i == 1) assertTrue(last >= 17 && last <= 22, "the whoosh comes in the last second, got " + last + " ticks");
			power(post, false);
		}
		assertTrue(took[1] >= took[0] + 15, "twice as far takes twice as long: " + took[0] + " and " + took[1] + " ticks");
		away = 0;
		missileSpeed(180);
	}

	private void theTimeFollowsTheDistance() {
		missileSpeed(50);
		// Flying away: as long as a shot at where it is then.
		UUID drone = shotAt(13);
		int asItWas = shotTicks();
		int blast = moveTo(39);
		blast += waitForTheBlast(drone);
		System.out.println("[blockflight-test] interceptor: flying away, drone gone after " + blast + " ticks instead of " + asItWas);
		takesAsLongAsItShould("flying away", blast);
		assertTrue(shotTicks() > asItWas + 30, "the test should fly farther away than that");
		power(post, false);
		// Towards it: sooner.
		drone = shotAt(39);
		asItWas = shotTicks();
		blast = moveTo(6);
		blast += waitForTheBlast(drone);
		System.out.println("[blockflight-test] interceptor: flying towards it, drone gone after " + blast + " ticks instead of " + asItWas);
		assertTrue(blast > 20 && blast < asItWas - 25, "flying towards it the shot is shorter than " + asItWas + " ticks, got " + blast);
		power(post, false);
		away = 0;
		missileSpeed(180);
	}

	private void outOfRangeGetsAway() {
		missileSpeed(50);
		server((level, player) -> ServerConfig.get().interceptorRange = 30);
		String before = counted();
		UUID drone = shotAt(13);
		moveTo(39);
		hang(3);
		assertTrue(shots(post) == 0 && !gone(drone), "out of its range there's no shot any more");
		hang(70);
		assertTrue(!gone(drone) && missiles(post) == 3, "it gets away, and it isn't shot at out there");
		assertTrue(!counted().equals(before) && counted().endsWith(before.substring(before.indexOf(','))), "fired, but no hit: " + before + ", now " + counted());
		server((level, player) -> ServerConfig.get().interceptorRange = 160);
		missileSpeed(180);
		moveTo(0);
		hangUntil("a shot, now that it's back", () -> missiles(post) == 2, 100);
		waitForTheBlast(drone);
		power(post, false);
	}

	/** Maps read them with /data, and they're still there when the world is opened again. */
	private void theCounters() {
		int[] saved = server((level, player) -> {
			InterceptorBlockEntity be = (InterceptorBlockEntity) level.getBlockEntity(post);
			var tag = be.saveWithoutMetadata(level.registryAccess());
			return new int[] {tag.getIntOr("fired", -1), tag.getIntOr("hits", -1)};
		});
		assertTrue(counted().equals(saved[0] + " fired, " + saved[1] + " hits") && saved[0] > saved[1] && saved[1] > 0, "saved: " + saved[0] + " and " + saved[1] + ", counted " + counted());
	}

	private void aButtonsShot() {
		missileSpeed(50); // so that the button is out again before the drone blows up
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
		missileSpeed(180);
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

	/** With a long shot: the other one has to stay out of it all the time. */
	private void blockedThenOneMissileForTwo() {
		away = 39;
		missileSpeed(50);
		setMissiles(post, 2);
		setMissiles(beside, 0);
		put(post.above().north(), Blocks.STONE);
		power(post, true);
		UUID drone = fly();
		hangUntil("an enemy on the scope for more than 2 seconds", () -> tracked() > 60, 120);
		assertTrue(missiles(post) == 2, "it doesn't shoot at what's right in front of its tubes");
		setMissiles(beside, 2);
		put(post.above().north(), Blocks.AIR);
		assertTrue(waitForTheBlast(drone) > 50, "that should be a long shot");
		ctx.waitTicks(20);
		assertTrue(missiles(post) + missiles(beside) == 3, "two interceptors on a radar shoot at an enemy one at a time: " + missiles(post) + " + " + missiles(beside) + " left");
		put(beside, Blocks.AIR);
		away = 0;
		missileSpeed(180);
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

	/** They're at the end of the server rules, a list that's longer than the screen. */
	private void theRulesOnTheScreen() {
		ctx.setScreen(() -> new ServerRulesScreen(null));
		ctx.waitFor(mc -> Gfx.screen() instanceof ServerRulesScreen r && r.loaded(), 100);
		ctx.runOnClient(mc -> Gfx.screen().mouseScrolled(100, 200, 0, -1000));
		ctx.waitTicks(3);
		List<String> shown = ctx.computeOnClient(mc -> Gfx.screen().children().stream().filter(AbstractWidget.class::isInstance).map(w -> ((AbstractWidget) w).getMessage().getString()).toList());
		ctx.takeScreenshot("65d-interceptor-rules");
		for (String rule : new String[] {"Interceptor range: 160 blocks", "Interceptor delay: 2.0 s", "Missile speed: 180 km/h"}) {
			assertTrue(shown.contains(rule), "the server rules should show \"" + rule + "\", they show " + shown);
		}
		ctx.setScreen(() -> null);
		ctx.waitTicks(3);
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
