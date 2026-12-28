package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.blockflight.Blockflight;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.screen.SettingsScreens;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.LostVideo;
import net.blockflight.config.Json;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.RadioItem;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What 0.10.0 put right: Freecam after a drone with a payload is gone, lava, the recipe book, settings files with a typo, and the units and places of the OSD.
 * (The keys shared with TaCZ need TaCZ, which there is only for the NeoForge and Forge versions.)
 */
final class FixesTest extends TestSite {
	private FixesTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(1300, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FixesTest(ctx, world).run();
	}

	@Override
	void test() {
		freecamAfterThePayloadDroneIsGone();
		lava();
		recipeBook();
		aTypoInTheSettings();
		osd();
		names();
	}

	/**
	 * Everything that a server with 0.10.1 or 0.9.6 has a name for. Mod loaders only let a game in that knows all the names a server has, so none of these may ever go or change, or
	 * nobody could update before their server does.
	 */
	private void names() {
		known("block", BuiltInRegistries.BLOCK, "antenna_mast drone_alarm drone_interceptor drone_jammer drone_net drone_radar radar_screen");
		known("block entity", BuiltInRegistries.BLOCK_ENTITY_TYPE, "drone_alarm drone_interceptor drone_radar radar_screen");
		known("entity", BuiltInRegistries.ENTITY_TYPE, "creative_kamikaze_drone drone dropped_warhead kamikaze_drone");
		known("component", BuiltInRegistries.DATA_COMPONENT_TYPE, "battery_charge dropper fiber_left linked_antenna linked_drone linked_kamikaze linked_radar payload prop_health tnt vtx"
			+ " warhead");
		known("item", BuiltInRegistries.ITEM, "antenna_mast ap_warhead creative_kamikaze_drone creative_warhead drone drone_10in drone_3in drone_7in drone_alarm drone_interceptor"
			+ " drone_jammer drone_net drone_radar fiber_spool goggles handheld_jammer he_warhead interceptor_missile kamikaze_drone lipo_battery lipo_battery_10in lipo_battery_3in"
			+ " lipo_battery_7in payload_dropper radar_map radar_screen radio spare_props thermal_warhead vtx_1g3 vtx_1w");
		// An old Kamikaze Drone from such a server is seen as a drone.
		clean();
		ctx.waitTicks(5);
		command(String.format(java.util.Locale.ROOT, "summon blockflight:kamikaze_drone %d %d %d", feet.getX(), feet.getY(), feet.getZ() - 3));
		ctx.waitTicks(10);
		int drones = server((level, player) -> level.getEntitiesOfClass(DroneEntity.class, new AABB(feet).inflate(6)).size());
		assertTrue(drones == 1, "an old Kamikaze Drone is a drone: " + drones);
		ctx.takeScreenshot("90-old-name");
		clean();
	}

	private static void known(String what, Registry<?> registry, String names) {
		for (String name : names.split(" ")) assertTrue(registry.containsKey(Blockflight.id(name)), "servers with 0.10.1 or 0.9.6 have the " + what + " " + name);
	}

	private void giveRadio() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().add(new ItemStack(ModItems.RADIO));
		});
		ctx.waitTicks(3);
	}

	private UUID drone(Vec3 where, Warhead warhead) {
		return world.getServer().computeOnServer(srv -> spawnDrone(srv, where, Frame.FIVE, true, warhead, null));
	}

	/** What the radio remembers: the drone it's linked to, and that this one carries a payload. */
	private String radio() {
		return server((level, player) -> {
			ItemStack radio = RadioItem.activeRadio(player);
			return (ItemData.has(radio, ModComponents.LINKED_DRONE) ? "linked" : "free") + (ItemData.has(radio, ModComponents.LINKED_ARMED) ? ", payload" : "");
		});
	}

	private FpvSession.Kind fliesAs() {
		return ctx.computeOnClient(mc -> FpvSession.get().active() ? FpvSession.get().kind() : null);
	}

	private void freecamAfterThePayloadDroneIsGone() {
		giveRadio();
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		UUID kamikaze = drone(at(0, 0, -3), Warhead.of(WarheadType.HE, 1));
		ctx.waitTicks(10);
		assertTrue(radio().equals("linked, payload"), "the radio should be linked to a drone with a payload: " + radio());
		gogglesOn();
		assertTrue(fliesAs() == FpvSession.Kind.ENTITY, "a linked drone with a payload always flies as the real one");
		gogglesOff();

		// Picked up: sneak, empty hand.
		onServer((level, player) -> {
			player.setShiftKeyDown(true);
			ItemStack radio = RadioItem.activeRadio(player).copy();
			player.getInventory().clearContent();
			player.getInventory().setItem(5, radio);
			DroneEntity d = (DroneEntity) level.getEntity(kamikaze);
			//? if >=26.1 {
			d.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			//?} else {
			/*d.interact(player, InteractionHand.MAIN_HAND);
			*///?}
			player.setShiftKeyDown(false);
		});
		ctx.waitTicks(5);
		assertTrue(gone(kamikaze), "it should be picked up");
		assertTrue(radio().equals("free"), "the radio forgets a drone that's gone: " + radio());
		gogglesOn();
		assertTrue(fliesAs() == FpvSession.Kind.FREECAM, "Freecam starts again once the drone is picked up");
		gogglesOff();

		// A radio that still remembers one that's gone, e.g. because it was in a chest.
		onServer((level, player) -> {
			ItemStack radio = RadioItem.activeRadio(player);
			ItemData.set(radio, ModComponents.LINKED_DRONE, UUID.randomUUID());
			ItemData.set(radio, ModComponents.LINKED_ARMED, Unit.INSTANCE);
		});
		ctx.waitTicks(5);
		gogglesOn();
		assertTrue(fliesAs() == FpvSession.Kind.FREECAM, "Freecam also starts if the radio remembers a drone that isn't there");
		gogglesOff();
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
		say("Freecam starts after a payload drone is gone");
	}

	private void lava() {
		BlockPos pool = feet.offset(-3, 0, -14);
		onServer((level, player) -> {
			setBox(level, pool.offset(-1, 0, -1), pool.offset(7, 1, 7), Blocks.STONE);
			setBox(level, pool, pool.offset(6, 1, 6), Blocks.LAVA);
		});
		giveRadio();
		Vec3 above = at(0, 6, -11);
		UUID flown = drone(at(0, 0, -3), null);
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(above);
		hang(above, 10);
		assertTrue(!gone(flown), "above the lava nothing happens to it");
		hang(at(0, 1, -11), 1);
		int ticks = waitUntil("a drone flown into lava should be gone", 20, () -> gone(flown));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		assertTrue(drones() == 0, "nothing is left of it");
		ctx.waitTicks(30);

		// Nobody flies this one: it falls in.
		UUID falls = drone(at(-2, 5, -11), null);
		waitUntil("a drone that falls into lava should be gone", 60, () -> gone(falls));

		// Armed, it goes off.
		UUID armed = drone(at(0, 0, -3), Warhead.of(WarheadType.HE, 3));
		ctx.waitTicks(10);
		gogglesOn();
		takeOff(above);
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		hang(above, 5);
		double health = zombie();
		hang(at(0, 1, -11), 1);
		waitUntil("the armed one should be gone", 20, () -> gone(armed));
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		double hurt = health - zombieHealth();
		assertTrue(hurt > 0, "an armed payload goes off in lava, and hurts whoever is beside it");
		say("lava: gone after %d ticks; an armed one hurt a zombie beside the pool by %.1f", ticks, hurt);
		clean();
		ctx.waitFor(mc -> !LostVideo.showing(), 60); // (the pictures after this should show something)
	}

	private int drones() {
		return server((level, player) -> level.getEntitiesOfClass(DroneEntity.class, new AABB(feet).inflate(40)).size()
			+ level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(feet).inflate(40), i -> i.getItem().is(ModItems.DRONE)).size());
	}

	/** A zombie that stands still beside the pool. Returns its health. */
	private double zombie() {
		command(String.format(java.util.Locale.ROOT, "summon minecraft:zombie %.1f %d %.1f {NoAI:1b,Tags:[\"lavatest\"],equipment:{head:{id:\"minecraft:carved_pumpkin\"}}}",
			at(0, 0, -5.5).x, feet.getY() + 1, at(0, 0, -6.6).z));
		ctx.waitTicks(3);
		return zombieHealth();
	}

	private double zombieHealth() {
		return server((level, player) -> level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, new AABB(feet).inflate(40)).stream()
			.mapToDouble(z -> z.getHealth()).findFirst().orElse(0));
	}

	/** Every recipe has its advancement, and getting a thing shows what it's for. */
	private void recipeBook() {
		List<String> missing = world.getServer().computeOnServer(srv -> srv.getRecipeManager().getRecipes().stream().map(r -> r.id().identifier())
			.filter(id -> id.getNamespace().equals(Blockflight.MOD_ID))
			.filter(id -> srv.getAdvancements().get(Blockflight.id("recipes/" + id.getPath())) == null).map(id -> id.getPath()).toList());
		assertTrue(missing.isEmpty(), "recipes that never show up in the recipe book: " + missing);
		int all = world.getServer().computeOnServer(srv -> (int) srv.getRecipeManager().getRecipes().stream()
			.filter(r -> r.id().identifier().getNamespace().equals(Blockflight.MOD_ID)).count());
		command("recipe take @a *");
		command("advancement revoke @a everything");
		ctx.waitTicks(3);
		assertTrue(!knows("he_warhead_3_tnt") && !knows("drone_7in"), "nothing unlocked yet");
		command("give @a minecraft:tnt");
		waitUntil("TNT unlocks the warheads", 40, () -> knows("he_warhead_3_tnt") && knows("ap_warhead"));
		assertTrue(!knows("drone_7in"), "TNT doesn't unlock drones");
		command("give @a minecraft:ender_eye");
		waitUntil("an ender eye unlocks the drones", 40, () -> knows("drone_7in") && knows("goggles") && knows("radio"));
		say("recipe book: %d recipes, each unlocks", all);
		onServer((level, player) -> player.getInventory().clearContent());
	}

	private boolean knows(String recipe) {
		return server((level, player) -> player.getRecipeBook().contains(
			net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Blockflight.id(recipe))));
	}

	/** Somebody types a Windows path into client.json as it is. */
	private void aTypoInTheSettings() {
		Path file = ctx.computeOnClient(mc -> Json.dir().resolve("client.json"));
		Path kept = file.resolveSibling("client.json.broken");
		try {
			ctx.runOnClient(mc -> ClientConfig.save());
			String good = Files.readString(file);
			String typed = good.replace("\"ffmpegPath\": \"\"", "\"ffmpegPath\": \"C:\\Users\\me\\ffmpeg.exe\"");
			assertTrue(!typed.equals(good), "the path should be in the file");
			Files.writeString(file, typed);
			ctx.runOnClient(mc -> ClientConfig.load());
			assertTrue(Files.readString(kept).equals(typed), "the file with the typo is kept as it was");
			ctx.waitTicks(3);
			assertTrue(ctx.computeOnClient(mc -> Json.takeBroken().isEmpty()), "the player has been told in the chat");
			ctx.takeScreenshot("90-broken-settings");
			Files.writeString(file, good);
			ctx.runOnClient(mc -> ClientConfig.load());
			assertTrue(ctx.computeOnClient(mc -> !ClientConfig.get().wind.enabled), "the test's own settings are back");
			Files.delete(kept);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		ctx.setScreen(() -> SettingsScreens.recording(null));
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> net.blockflight.client.render.Gfx.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0 - 90, 100, 0, -20));
		ctx.waitTicks(3);
		ctx.takeScreenshot("90-ffmpeg-path");
		ctx.setScreen(() -> null);
		say("a settings file with a typo is kept");
	}

	private void osd() {
		giveRadio();
		drone(at(0, 0, -3), null);
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> OsdStore.get().metric = false);
		gogglesOn();
		ctx.takeScreenshot("90-osd-in-feet");
		gogglesOff();
		ctx.runOnClient(mc -> OsdStore.get().metric = true);
	}
}
