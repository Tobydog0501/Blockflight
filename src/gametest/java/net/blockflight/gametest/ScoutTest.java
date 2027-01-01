package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;
import static net.blockflight.gametest.FpvClientGameTest.sticks;

import java.util.List;
import java.util.UUID;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.block.entity.RadarLinkedBlockEntity;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.radar.RadarPictures;
import net.blockflight.client.render.OsdData;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.ScoutFinds;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.DummyPayloadItem;
import net.blockflight.network.ModPayloads.HandheldRadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Frame;
import net.blockflight.radar.RadarTracks;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Scouts;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/** The three items of 0.12.0: the Handheld Radar, the Scout Component and the Dummy Payload. Everything is east of the player. */
final class ScoutTest extends TestSite {
	private ScoutTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(4300, 0, 1500));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new ScoutTest(ctx, world).run();
	}

	@Override
	void test() {
		step("parts", this::parts);
		step("handheld", this::handheld);
		step("scout", this::scout);
		step("dummy", this::dummy);
	}

	//? if >=26.1 {
	private static final EntityType<? extends Mob> HUSK = net.minecraft.world.entity.EntityTypes.HUSK;
	private static final EntityType<? extends Mob> PIG = net.minecraft.world.entity.EntityTypes.PIG;
	//?} else {
	/*private static final EntityType<? extends Mob> HUSK = EntityType.HUSK;
	private static final EntityType<? extends Mob> PIG = EntityType.PIG;
	*///?}

	// ------------------------------------------------------------------ fitting them

	private static DroneEntity put(ServerLevel level, ServerPlayer player, Frame frame, Vec3 at) {
		DroneEntity d = ModEntities.DRONE.create(level, EntitySpawnReason.COMMAND);
		d.setFrame(frame);
		d.installBattery(1);
		d.setPos(at);
		d.setOwner(player.getUUID());
		level.addFreshEntity(d);
		return d;
	}

	private static void click(ServerPlayer player, DroneEntity drone, ItemStack with) {
		player.setItemInHand(InteractionHand.MAIN_HAND, with);
		//? if >=26.1 {
		drone.interact(player, InteractionHand.MAIN_HAND, drone.position());
		//?} else {
		/*drone.interact(player, InteractionHand.MAIN_HAND);
		*///?}
	}

	private void parts() {
		String problem = server((level, player) -> {
			player.setGameMode(GameType.SURVIVAL);
			player.getInventory().clearContent();
			for (Frame f : Frame.values()) {
				DroneEntity d = put(level, player, f, at(3, 0, 0));
				click(player, d, new ItemStack(ModItems.SCOUT_COMPONENT, 2));
				if (!d.isScout() || player.getMainHandItem().getCount() != 1) return "a Scout Component goes on a " + f;
				if (Math.abs(d.payloadGrams() - 80) > 0.01 || d.canBeArmed()) return "it weighs 80 g and can't be armed: " + d.payloadGrams();
				click(player, d, new ItemStack(ModItems.SCOUT_COMPONENT, 2));
				if (player.getMainHandItem().getCount() != 2) return "a second one doesn't go on a " + f;
				ItemStack item = d.droneStack();
				DroneEntity again = put(level, player, Frame.FIVE, at(5, 0, 0));
				again.copyFromStack(item);
				if (!again.isScout() || again.frame() != f) return "picked up and put down again it still has it";
				again.discard();
				click(player, d, DummyPayloadItem.stack(3));
				boolean fits = f.carriesPayload() && 900 <= f.maxPayloadGrams();
				if (d.hasDummy() != fits || d.isScout() == fits) return "900 g of dummy on a " + f + ": " + d.payloadKind();
				if (fits && (d.dummySand() != 3 || Math.abs(d.payloadGrams() - 900) > 0.01)) return "it weighs 900 g: " + d.payloadGrams();
				if (fits && player.getInventory().countItem(ModItems.SCOUT_COMPONENT) != 1) return "the Scout Component comes back: " + player.getInventory().countItem(ModItems.SCOUT_COMPONENT);
				if (fits) {
					item = d.droneStack();
					if (!Integer.valueOf(3).equals(ItemData.get(item, ModComponents.DUMMY)) || ItemData.has(item, ModComponents.SCOUT)) return "the drone's item has the dummy";
					click(player, d, DummyPayloadItem.stack(8));
					boolean heavy = 2400 <= f.maxPayloadGrams();
					if (d.dummySand() != (heavy ? 8 : 3)) return "2400 g on a " + f + ": " + d.dummySand();
					click(player, d, new ItemStack(ModItems.PAYLOAD_DROPPER));
					if (d.hasDropper()) return "no dropper beside a dummy";
					ItemStack he = new ItemStack(ModItems.HE_WARHEAD);
					ItemData.set(he, ModComponents.TNT, 3);
					click(player, d, he);
					if (!d.isKamikaze() || d.hasDummy() || !d.canBeArmed()) return "a warhead takes the dummy's place";
				}
				player.getInventory().clearContent();
				click(player, d, ItemStack.EMPTY);
				if (d.hasPayload() || player.getInventory().isEmpty()) return "an empty hand takes it off a " + f;
				click(player, d, new ItemStack(ModItems.PAYLOAD_DROPPER));
				if (f.carriesPayload()) {
					click(player, d, DummyPayloadItem.stack(1));
					click(player, d, new ItemStack(ModItems.SCOUT_COMPONENT));
					if (!d.hasDropper() || d.bombCount() != 0) return "with a dropper on neither goes on";
				}
				player.getInventory().clearContent();
				d.discard();
			}
			for (String recipe : new String[] {"scout_component", "handheld_radar", "dummy_payload", "dummy_payload_2_sand", "dummy_payload_8_sand"}) {
				var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, net.blockflight.Blockflight.id(recipe));
				if (level.recipeAccess().byKey(key).isEmpty()) return "there's no recipe " + recipe;
			}
			player.setGameMode(GameType.CREATIVE);
			return null;
		});
		assertTrue(problem == null, problem);
	}

	// ------------------------------------------------------------------ the Handheld Radar

	private HandheldRadarS2C around() {
		return ctx.computeOnClient(mc -> RadarPictures.around());
	}

	/** Alex's drone, as the player's Handheld Radar has it: how far east and south of the player, or null. */
	private double[] contact() {
		return ctx.computeOnClient(mc -> {
			HandheldRadarS2C p = RadarPictures.around();
			if (p == null || p.contacts().isEmpty()) return null;
			RadarTracks.Contact c = p.contacts().get(0);
			return new double[] {c.dx() + p.x() - mc.player.getX(), c.dz() + p.z() - mc.player.getZ(), c.height(), c.friend() ? 1 : 0, p.contacts().size()};
		});
	}

	private void hover(UUID drone, Vec3 where, int ticks) {
		for (int i = 0; i < ticks; i++) {
			onServer((level, player) -> ((DroneEntity) level.getEntity(drone)).applyState(where.x, where.y, where.z, 0, 0, 0, new Quaterniond(), 0.5F, true));
			ctx.waitTicks(1);
		}
	}

	private void handheld() {
		OtherPilot alex = world.getServer().computeOnServer(srv -> OtherPilot.join(srv, "Alex", at(-10, 0, 10)));
		try {
			UUID id = server((level, player) -> {
				player.getInventory().clearContent();
				DroneEntity d = put(level, player, Frame.FIVE, at(2, 0, 0));
				alex.fly(d);
				player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.HANDHELD_RADAR));
				return d.getUUID();
			});
			hover(id, at(30, 12, -20), 60);
			double[] c = contact();
			assertTrue(c != null && c[4] == 1, "it's on the scope");
			assertTrue(Math.abs(c[0] - 30) < 0.5 && Math.abs(c[1] + 20) < 0.5 && Math.abs(c[2] - 12) <= 1 && c[3] == 0, "30 east, 20 north, 12 up and an enemy: " + java.util.Arrays.toString(c));
			ctx.takeScreenshot("12-handheld-radar");
			tp(feet.offset(-12, 0, 4), 180, 0);
			hover(id, at(30, 12, -20), 30);
			c = contact();
			assertTrue(c != null && Math.abs(c[0] - 42) < 0.5 && Math.abs(c[1] + 24) < 0.5, "the player has walked, the drone hasn't: " + java.util.Arrays.toString(c));
			tp(feet, 180, 0);
			command("team add red");
			command("team join red @a");
			hover(id, at(30, 12, -20), 45);
			c = contact();
			assertTrue(c != null && c[3] == 1, "in the same team it's a friend");
			command("team remove red");
			hover(id, at(30, 2, -20), 60);
			assertTrue(contact() == null, "2 blocks up is too low");
			hover(id, at(55, 12, 0), 50);
			assertTrue(contact() != null, "56 blocks away a 5\" is still seen");
			hover(id, at(62, 12, 0), 60);
			assertTrue(contact() == null, "63 blocks away it isn't");
			onServer((level, player) -> setBox(level, feet.offset(8, 0, -24), feet.offset(9, 20, 8), Blocks.STONE));
			hover(id, at(30, 12, 0), 60);
			assertTrue(contact() == null, "nor behind a wall");
			onServer((level, player) -> setBox(level, feet.offset(8, 0, -24), feet.offset(9, 20, 8), Blocks.AIR));
			// The other hand, with a map in this one: both scopes.
			BlockPos radar = feet.offset(-6, 0, -4);
			put(radar, ModBlocks.DRONE_RADAR);
			onServer((level, player) -> {
				((RadarBlockEntity) level.getBlockEntity(radar)).setOwner(player.getUUID());
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.HANDHELD_RADAR));
				ItemStack map = new ItemStack(ModItems.RADAR_MAP);
				ItemData.set(map, ModComponents.LINKED_RADAR, GlobalPos.of(level.dimension(), radar));
				player.setItemInHand(InteractionHand.OFF_HAND, map);
			});
			hover(id, at(30, 12, 0), 70);
			assertTrue(contact() != null && !ctx.computeOnClient(mc -> RadarPictures.handheld(radar).contacts()).isEmpty(), "on both");
			ctx.takeScreenshot("12-handheld-radar-and-map");
			onServer((level, player) -> ServerConfig.get().handheldRadarRange = 0);
			hover(id, at(30, 12, 0), 25);
			assertTrue(around().range() == 0 && around().contacts().isEmpty(), "switched off by the server's rules");
			ctx.takeScreenshot("12-handheld-radar-off");
			onServer((level, player) -> {
				ServerConfig.get().handheldRadarRange = 80;
				player.getInventory().clearContent();
			});
			hover(id, at(30, 12, 0), 70);
			assertTrue(around() == null, "without one in the hand nothing comes in");
		} finally {
			onServer((level, player) -> ServerConfig.get().handheldRadarRange = 80);
			command("team remove red");
			world.getServer().computeOnServer(srv -> {
				alex.leave();
				return null;
			});
			clean();
		}
	}

	// ------------------------------------------------------------------ the Scout Component

	/** Keeps the flown drone at a point, its camera so many degrees below the horizon, looking east. */
	private void look(Vec3 where, double down, int ticks) {
		double camera = ctx.computeOnClient(mc -> FpvSession.get().flightProfile().cameraAngle);
		for (int i = 0; i < ticks; i++) {
			ctx.runOnClient(mc -> {
				DroneState st = FpvSession.get().state();
				st.pos.set(where.x, where.y, where.z);
				st.vel.zero();
				st.omega.zero();
				st.rot.identity().rotateY(Math.toRadians(-90)).rotateX(Math.toRadians(-down - camera));
			});
			ctx.waitTicks(1);
		}
	}

	private List<Integer> marked() {
		return ctx.computeOnClient(mc -> ScoutFinds.marked().stream().map(f -> f.entity()).sorted().toList());
	}

	private int entity(UUID id) {
		return server((level, player) -> level.getEntity(id).getId());
	}

	private void scout() {
		command("team add red");
		command("team add blue");
		command("team join red @a");
		OtherPilot alex = world.getServer().computeOnServer(srv -> OtherPilot.join(srv, "Alex", at(22, 0, 4)));
		OtherPilot kim = world.getServer().computeOnServer(srv -> OtherPilot.join(srv, "Kim", at(22, 0, -4)));
		command("team join blue Alex");
		command("team join red Kim");
		BlockPos radar = feet.offset(-6, 0, -4);
		BlockPos screen = feet.offset(-4, 0, -4);
		put(radar, ModBlocks.DRONE_RADAR);
		put(screen, ModBlocks.RADAR_SCREEN);
		UUID husk = mob(HUSK, at(20, 0, 0));
		UUID pig = mob(PIG, at(18, 0, 2));
		try {
			onServer((level, player) -> {
				((RadarBlockEntity) level.getBlockEntity(radar)).setOwner(player.getUUID());
				((RadarLinkedBlockEntity) level.getBlockEntity(screen)).setLink(GlobalPos.of(level.dimension(), radar));
				alex.player.setGameMode(GameType.SURVIVAL);
				kim.player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
			});
			UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(3, 0, 0), Frame.THREE, true, null, null));
			onServer((level, player) -> ((DroneEntity) level.getEntity(id)).setScout(true));
			ctx.waitTicks(10);
			gogglesOn();
			Vec3 up = at(4, 8, 0);
			takeOff(up);
			look(up, -60, 110);
			assertTrue(marked().isEmpty(), "nothing in the sky: " + marked());
			look(up, 15, 6);
			assertTrue(marked().isEmpty(), "not at once: " + marked());
			look(up, 15, 17);
			int alexId = server((level, player) -> alex.player.getId());
			assertTrue(marked().equals(java.util.stream.Stream.of(entity(husk), alexId).sorted().toList()), "the husk " + entity(husk) + " and Alex " + alexId + ", not the pig, nor Kim, nor the pilot: " + marked());
			assertTrue("SCOUT 2".equals(ctx.computeOnClient(mc -> OsdData.fromSession(FpvSession.get()).payloadName)), "the OSD counts them");
			ctx.takeScreenshot("12-scout-brackets");
			// Somebody behind a wall is remembered for 5 seconds, where they were.
			onServer((level, player) -> {
				setBox(level, feet.offset(15, 0, -12), feet.offset(15, 14, 12), Blocks.STONE);
				alex.stand(at(22, 0, 9));
			});
			look(up, 15, 30);
			assertTrue(marked().size() == 2 && ctx.computeOnClient(mc -> ScoutFinds.marked().stream().noneMatch(ScoutFinds::seen)), "behind a wall they aren't seen any more, but still marked");
			double z = ctx.computeOnClient(mc -> ScoutFinds.marked().stream().filter(f -> f.entity() == alexId).findFirst().get().z()) - at(0, 0, 0).z;
			assertTrue(Math.abs(z - 4) < 0.1, "Alex's mark is where they were, not where they went: " + z);
			ctx.takeScreenshot("12-scout-brackets-hidden");
			look(up, 15, 85);
			assertTrue(marked().isEmpty(), "after 5 seconds they're forgotten: " + marked());
			onServer((level, player) -> setBox(level, feet.offset(15, 0, -12), feet.offset(15, 14, 12), Blocks.AIR));
			// Looking away, and straight down.
			look(up, -60, 20);
			assertTrue(marked().isEmpty(), "what isn't in the picture isn't marked: " + marked());
			ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));
			look(at(20, 12, 0), -60, 25);
			assertTrue(marked().contains(entity(husk)), "with the camera straight down, what's below it: " + marked());
			ctx.takeScreenshot("12-scout-down");
			ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));
			look(up, -60, 110);
			assertTrue(marked().isEmpty(), "and forgotten again");
			// A full jam lets no picture through, and there's the server's range.
			BlockPos jammer = feet.offset(4, 1, 8);
			onServer((level, player) -> {
				level.setBlockAndUpdate(jammer.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(jammer, ModBlocks.DRONE_JAMMER.defaultBlockState().setValue(net.blockflight.block.JammerBlock.POWERED, true));
			});
			look(up, 15, 30);
			assertTrue(server((level, player) -> ((DroneEntity) level.getEntity(id)).jam()) >= 1, "the jammer works");
			assertTrue(marked().isEmpty() && server((level, player) -> Scouts.spots(level, player.getUUID(), null, 0, 0)).isEmpty(), "jammed: " + marked());
			onServer((level, player) -> {
				level.setBlockAndUpdate(jammer, Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(jammer.below(), Blocks.AIR.defaultBlockState());
				ServerConfig.get().scoutRange = 12;
			});
			look(up, 15, 25);
			assertTrue(marked().isEmpty(), "too far away: " + marked());
			onServer((level, player) -> ServerConfig.get().scoutRange = 64);
			look(up, 15, 25);
			assertTrue(marked().size() == 2, "and there they are again: " + marked());
			gogglesOff();

			// On the radars of their team: the map, the screen, the Handheld Radar.
			onServer((level, player) -> {
				player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.HANDHELD_RADAR));
				ItemStack map = new ItemStack(ModItems.RADAR_MAP);
				ItemData.set(map, ModComponents.LINKED_RADAR, GlobalPos.of(level.dimension(), radar));
				player.setItemInHand(InteractionHand.MAIN_HAND, map);
			});
			ctx.waitTicks(12);
			ctx.takeScreenshot("12-marks-on-radars");
			List<Spot> onMap = ctx.computeOnClient(mc -> RadarPictures.handheldSpots());
			List<Spot> onScreen = ctx.computeOnClient(mc -> RadarPictures.spots(screen));
			HandheldRadarS2C inHand = around();
			assertTrue(onMap.size() == 2 && onScreen.size() == 2 && inHand != null && inHand.spots().size() == 2, "both on the map, the screen and the Handheld Radar: " + onMap + ", " + onScreen + ", " + inHand);
			assertTrue(onMap.stream().anyMatch(s -> Math.abs(s.dx() - 26) < 0.6 && Math.abs(s.dz() - 4) < 0.6), "the husk is 26 blocks east and 4 south of the radar: " + onMap);
			assertTrue(inHand.spots().stream().anyMatch(s -> Math.abs(s.dx() + inHand.x() - at(20, 0, 0).x) < 0.6 && Math.abs(s.dz() + inHand.z() - at(0, 0, 0).z) < 0.6), "and in its place on the Handheld Radar: " + inHand);
			// Not on an enemy's.
			onServer((level, player) -> ((RadarBlockEntity) level.getBlockEntity(radar)).setOwner(alex.player.getUUID()));
			ctx.waitTicks(20);
			assertTrue(ctx.computeOnClient(mc -> RadarPictures.handheldSpots()).isEmpty() && around().spots().size() == 2, "the enemy's radar doesn't show them");
			ctx.waitTicks(100);
			assertTrue(around().spots().isEmpty(), "after a while they're gone everywhere");
		} finally {
			onServer((level, player) -> ServerConfig.get().scoutRange = 64);
			command("team remove red");
			command("team remove blue");
			world.getServer().computeOnServer(srv -> {
				alex.leave();
				kim.leave();
				for (UUID u : new UUID[] {husk, pig}) if (srv.overworld().getEntity(u) != null) srv.overworld().getEntity(u).discard();
				return null;
			});
			clean();
		}
	}

	// ------------------------------------------------------------------ the Dummy Payload

	/** Flies into something and returns what the game says to that. */
	private String flyInto(Vec3 from, double speed, double yaw) {
		clearOverlay();
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.pos.set(from.x, from.y, from.z);
			st.rot.identity().rotateY(Math.toRadians(yaw)).rotateX(Math.toRadians(-FpvSession.get().flightProfile().cameraAngle));
			st.omega.zero();
			st.vel.set(speed, 0, 0);
		});
		for (int i = 0; i < 60 && overlay().isEmpty(); i++) ctx.waitTicks(1);
		return overlay();
	}

	private void dummy() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(8, new ItemStack(ModItems.RADIO));
			setBox(level, feet.offset(12, 0, -8), feet.offset(12, 10, 8), Blocks.STONE);
		});
		UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at(3, 0, 0), Frame.FIVE, true, null, null));
		onServer((level, player) -> ((DroneEntity) level.getEntity(id)).setDummy(3));
		ctx.waitTicks(10);
		ctx.takeScreenshot("12-dummy-on-the-ground");
		gogglesOn();
		Vec3 near = at(7, 5, 0);
		takeOff(near);
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		hang(near, 5);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().payloadArmed()) && !server((level, player) -> ((DroneEntity) level.getEntity(id)).isPayloadArmed()), "it can't be armed");
		assertTrue("DUMMY 900G".equals(ctx.computeOnClient(mc -> OsdData.fromSession(FpvSession.get()).payloadName)), "the OSD says what it is");
		String said = flyInto(near, 12, -90);
		assertTrue(said.startsWith("Good hit"), "12 m/s, nose first: " + said);
		assertTrue(server((level, player) -> level.getEntity(id) != null) && is(feet.offset(12, 5, 0), Blocks.STONE), "nothing has gone off");
		// (What was said stays on the screen for 3 seconds, and the next hit counts only after a while without one.)
		hang(near, 70);
		said = flyInto(near, 12, 90);
		assertTrue(said.startsWith("Not with the nose"), "backwards: " + said);
		hang(near, 70);
		said = flyInto(at(10.6, 5, 0), 1.6, -90);
		assertTrue(said.startsWith("Too slow"), "1.6 m/s: " + said);
		onServer((level, player) -> setBox(level, feet.offset(12, 0, -8), feet.offset(12, 10, 8), Blocks.AIR));
		hang(near, 70);
		UUID pig = mob(PIG, at(10, 5, 0));
		onServer((level, player) -> level.getEntity(pig).setNoGravity(true));
		ctx.waitTicks(5);
		said = flyInto(at(6, 6, 0), 12, -90); // (it sinks half a block on the way)
		assertTrue(said.startsWith("Good hit"), "into a pig: " + said);
		assertTrue(server((level, player) -> ((Mob) level.getEntity(pig)).getHealth() == ((Mob) level.getEntity(pig)).getMaxHealth()), "it doesn't mind");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		gogglesOff();
		onServer((level, player) -> level.getEntity(pig).discard());
		clean();
	}
}
