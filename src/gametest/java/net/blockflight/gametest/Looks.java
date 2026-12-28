package net.blockflight.gametest;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/**
 * Pictures of everything the mod draws in the world: drones with all their parts, items (in the hand, on the ground, in frames, in
 * slots), the goggles on a head and the blocks. To look at, not to pass or fail: BLOCKFLIGHT_TEST_ONLY=looks. They end up beside the
 * other screenshots, as looks-*.png.
 */
final class Looks {
	/** Middle of the stage's floor, high up in clear air. */
	private static final int X = 900;
	private static final int Y = 150;
	private static final int Z = 900;

	private static final String[] ALL_ITEMS = {
		"drone_3in[blockflight:battery_charge=1.0f]", "drone[blockflight:battery_charge=1.0f]", "drone_7in[blockflight:battery_charge=1.0f]",
		"drone_10in[blockflight:battery_charge=1.0f,blockflight:warhead={type:\"ap\",tnt:6}]",
		"lipo_battery_3in", "lipo_battery", "lipo_battery_7in", "lipo_battery_10in",
		"spare_props", "payload_dropper", "vtx_1w", "vtx_1g3",
		"he_warhead[blockflight:tnt=1]", "he_warhead[blockflight:tnt=8]", "thermal_warhead[blockflight:tnt=3]", "ap_warhead[blockflight:tnt=3]",
		"creative_warhead", "goggles", "radio", "handheld_jammer",
		"radar_map", "drone_jammer", "drone_radar", "radar_screen", "drone_alarm", "drone_interceptor", "interceptor_missile", "direction_finder", "drone_crew",
	};
	/** All of them, or those that BLOCKFLIGHT_LOOKS_ITEMS names. */
	private static final String[] ITEMS = System.getenv("BLOCKFLIGHT_LOOKS_ITEMS") != null ? System.getenv("BLOCKFLIGHT_LOOKS_ITEMS").split(",") : ALL_ITEMS;

	private final ClientGameTestContext ctx;
	private final TestSingleplayerContext world;
	private final List<UUID> drones = new ArrayList<>();

	private Looks(ClientGameTestContext ctx, TestSingleplayerContext world) {
		this.ctx = ctx;
		this.world = world;
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		Looks l = new Looks(ctx, world);
		l.stage();
		String only = System.getenv().getOrDefault("BLOCKFLIGHT_LOOKS", "drones,flying,far,items,worn,slots,blocks,cost");
		for (String part : only.split(",")) {
			switch (part) {
				case "drones" -> l.drones();
				case "flying" -> l.flying();
				case "far" -> l.far();
				case "items" -> l.items();
				case "worn" -> l.worn();
				case "slots" -> l.slots();
				case "blocks" -> l.blocks();
				case "cost" -> l.cost();
				default -> throw new AssertionError("no such part: " + part);
			}
		}
	}

	private void command(String format, Object... args) {
		world.getServer().runCommand(String.format(Locale.ROOT, format, args));
	}

	private void stage() {
		command("gamemode creative @a");
		command("time set noon");
		command("weather clear");
		command("tp @a %d.5 %d %d.5 180 0", X, Y + 1, Z + 4);
		ctx.waitTicks(60);
		command("fill %d %d %d %d %d %d air", X - 24, Y, Z - 24, X + 24, Y + 12, Z + 12);
		command("fill %d %d %d %d %d %d smooth_stone", X - 24, Y - 1, Z - 24, X + 24, Y - 1, Z + 12);
		command("fill %d %d %d %d %d %d light_gray_concrete", X - 24, Y, Z - 24, X + 24, Y + 11, Z - 24);
		command("tp @a %d.5 %d %d.5 180 0", X, Y, Z + 4);
		ctx.waitTicks(80);
	}

	// ------------------------------------------------------------------ camera

	/** A picture with the eye at one point looking at another (from the stage's middle), without hands or HUD. */
	private Path shot(String name, int fov, double ex, double ey, double ez, double tx, double ty, double tz) {
		double dx = tx - ex;
		double dy = ty - ey;
		double dz = tz - ez;
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		double pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		command("gamemode spectator @a");
		command("tp @a %.4f %.4f %.4f %.3f %.3f", X + 0.5 + ex, Y + ey - 1.62, Z + 0.5 + ez, yaw, pitch);
		hud(true);
		ctx.runOnClient(mc -> mc.options.fov().set(fov));
		hold(8);
		Path file = picture(name, 1280, 720);
		ctx.runOnClient(mc -> mc.options.fov().set(70));
		hud(false);
		return file;
	}

	private Path picture(String name, int w, int h) {
		return ctx.takeScreenshot(TestScreenshotOptions.of(name).withSize(w, h).disableCounterPrefix());
	}

	private boolean hidden;

	private void hud(boolean hide) {
		if (hidden != hide) {
			ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			ctx.waitTicks(1);
			hidden = hide;
		}
	}

	// ------------------------------------------------------------------ drones

	private record Pose(double x, double y, double z, Quaterniond rot, float motor) {
	}

	/** Drones held in the air until {@link #clear}. */
	private final List<Pose> held = new ArrayList<>();

	private UUID drone(double x, double y, double z, double yaw, Frame frame, boolean pack, Warhead warhead, List<Warhead> bombs, float... props) {
		UUID id = world.getServer().computeOnServer(srv -> {
			UUID made = FpvClientGameTest.spawnDrone(srv, new Vec3(X + 0.5 + x, Y + y, Z + 0.5 + z), frame, pack, warhead, bombs);
			var d = (DroneEntity) srv.overworld().getEntity(made);
			d.setInitialYaw((float) yaw);
			if (props.length > 0) d.setWear(1, props, 25);
			return made;
		});
		drones.add(id);
		held.add(null);
		return id;
	}

	/** The same, but it hangs in the air, turned by yaw, pitch (nose down) and roll, with its motors at {@code motor}. */
	private UUID hung(double x, double y, double z, double yaw, double pitch, double roll, float motor, Frame frame, boolean pack, Warhead warhead,
		List<Warhead> bombs, float... props) {
		UUID id = drone(x, y, z, yaw, frame, pack, warhead, bombs, props);
		held.set(held.size() - 1, new Pose(x, y, z, new Quaterniond().rotateY(Math.PI - Math.toRadians(yaw)).rotateX(-Math.toRadians(pitch))
			.rotateZ(-Math.toRadians(roll)), motor));
		return id;
	}

	private void hold(int ticks) {
		for (int i = 0; i < ticks; i++) {
			world.getServer().runOnServer(srv -> {
				for (int d = 0; d < drones.size(); d++) {
					Pose p = held.get(d);
					if (p != null && srv.overworld().getEntity(drones.get(d)) instanceof DroneEntity drone) {
						drone.applyState(X + 0.5 + p.x, Y + p.y, Z + 0.5 + p.z, 0, 0, 0, p.rot, p.motor, p.motor > 0);
					}
				}
			});
			ctx.waitTick();
		}
	}

	private void clear() {
		world.getServer().runOnServer(srv -> {
			for (UUID id : drones) {
				var e = srv.overworld().getEntity(id);
				if (e != null) e.discard();
			}
		});
		drones.clear();
		held.clear();
		ctx.waitTicks(2);
	}

	private static Warhead warhead(WarheadType type, int tnt) {
		return Warhead.of(type, tnt);
	}

	private void drones() {
		drone(-1.05, 0, 0, 205, Frame.THREE, true, null, null);
		drone(-0.45, 0, 0, 205, Frame.FIVE, true, null, null);
		drone(0.2, 0, 0, 205, Frame.SEVEN, true, null, null);
		drone(1.0, 0, 0, 205, Frame.TEN, true, null, null);
		ctx.waitTicks(40);
		shot("looks-01-frames", 40, 0, 1.0, 2.2, 0, 0.05, 0);
		clear();

		drone(0, 0, 0, 215, Frame.FIVE, true, null, null);
		ctx.waitTicks(40);
		shot("looks-02-5in", 30, 0.1, 0.42, 0.75, 0, 0.05, 0);
		shot("looks-02b-5in-behind", 30, -0.35, 0.5, -0.7, 0, 0.05, 0);
		shot("looks-02c-5in-side", 30, 0.8, 0.12, 0.1, 0, 0.06, 0);
		clear();

		drone(0, 0, 0, 215, Frame.FIVE, false, null, null);
		ctx.waitTicks(40);
		shot("looks-03-5in-no-pack", 30, 0.1, 0.62, 0.55, 0, 0.05, 0);
		clear();

		drone(-0.33, 0, 0, 215, Frame.THREE, true, null, null);
		drone(0.28, 0, 0, 215, Frame.SEVEN, true, null, null);
		ctx.waitTicks(40);
		shot("looks-04-3in-7in", 30, 0, 0.6, 1.05, 0, 0.04, 0);
		clear();
		drone(0, 0, 0, 215, Frame.TEN, true, null, null);
		ctx.waitTicks(40);
		shot("looks-04b-10in", 30, 0.2, 0.75, 1.1, 0, 0.06, 0);
		clear();

		drone(-0.25, 0, 0, 200, Frame.FIVE, true, null, null, 0.93F, 0.75F, 0.4F, 0);
		ctx.waitTicks(40);
		shot("looks-05-broken-props", 30, -0.25, 0.65, 0.45, -0.25, 0.05, 0);
		clear();

		// The heaviest warheads each frame carries, parked: on longer legs, clear of the ground.
		drone(-0.8, 0, 0, 235, Frame.FIVE, true, warhead(WarheadType.AP, 3), null);
		drone(-0.2, 0, 0, 235, Frame.SEVEN, true, warhead(WarheadType.THERMAL, 5), null);
		drone(0.6, 0, 0, 235, Frame.TEN, true, warhead(WarheadType.THERMAL, 8), null);
		ctx.waitTicks(40);
		shot("looks-05b-parked-payloads", 40, 0, 0.35, 1.7, 0, 0.1, 0);
		shot("looks-05c-parked-10in", 30, 0.75, 0.12, 0.95, 0.6, 0.1, 0);
		clear();
	}

	private void flying() {
		hung(0, 1.5, 0, 215, 0, 0, 0, Frame.FIVE, true, null, null);
		shot("looks-06-5in-from-below", 30, 0.35, 1.05, 0.65, 0, 1.5, 0);
		clear();

		// Glowing, as after a spectral arrow: an outline around all of it.
		UUID glowing = hung(0, 1.5, 0, 215, 10, 0, 0, Frame.FIVE, true, warhead(WarheadType.HE, 3), null);
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(glowing).setGlowingTag(true));
		shot("looks-06b-glowing", 30, 0.35, 1.85, 0.8, 0, 1.47, 0);
		clear();

		hung(-0.9, 1.5, 0, 235, 0, 0, 0, Frame.FIVE, true, warhead(WarheadType.HE, 3), null);
		hung(-0.4, 1.5, 0, 235, 0, 0, 0, Frame.FIVE, true, warhead(WarheadType.THERMAL, 3), null);
		hung(0.1, 1.5, 0, 235, 0, 0, 0, Frame.FIVE, true, warhead(WarheadType.AP, 3), null);
		hung(0.6, 1.5, 0, 235, 0, 0, 0, Frame.FIVE, true, Warhead.creative(WarheadType.AP, 100), null);
		shot("looks-07-warheads", 40, 0, 1.3, 1.6, -0.15, 1.46, 0);
		clear();

		hung(-0.5, 1.5, 0, 225, 0, 0, 0, Frame.TEN, true, warhead(WarheadType.AP, 8), null);
		hung(0.5, 1.5, 0, 225, 0, 0, 0, Frame.TEN, true, null, List.of(warhead(WarheadType.HE, 1), warhead(WarheadType.THERMAL, 1),
			warhead(WarheadType.AP, 1), warhead(WarheadType.HE, 1), warhead(WarheadType.HE, 1)));
		shot("looks-08-10in-payloads", 40, 0, 1.2, 1.7, 0, 1.45, 0);
		clear();

		hung(-0.45, 1.5, 0, 200, 0, 0, 0.06F, Frame.FIVE, true, null, null);
		hung(0.1, 1.5, 0, 200, 25, 10, 0.45F, Frame.FIVE, true, null, null);
		hung(0.65, 1.55, 0, 200, 55, -25, 1F, Frame.SEVEN, true, null, null);
		shot("looks-09-spinning", 40, 0, 1.9, 1.5, 0.1, 1.5, 0);
		clear();

		// Bombs falling away from a dropper.
		world.getServer().runOnServer(srv -> {
			var level = srv.overworld();
			int i = 0;
			for (WarheadType type : WarheadType.values()) {
				var drone = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				drone.setFrame(Frame.TEN);
				drone.setPos(X + 0.1 + 0.4 * i++, Y + 4, Z + 0.5);
				drone.setDeltaMovement(0, 0, -0.25);
				level.addFreshEntity(net.blockflight.entity.DroppedWarheadEntity.create(level, warhead(type, 1 + 3 * i), drone, null));
			}
		});
		command("gamemode spectator @a");
		command("tp @a %.3f %.3f %.3f -100 20", X - 1.6, Y + 2.2, Z - 0.8);
		hud(true);
		ctx.waitTicks(7);
		picture("looks-10-falling-bombs", 1280, 720);
		ctx.waitTicks(40);
		command("fill %d %d %d %d %d %d smooth_stone", X - 24, Y - 1, Z - 24, X + 24, Y - 1, Z + 12);
	}

	/** The same drone near and far, where a simpler model takes over. */
	private void far() {
		double[] away = {1.5, 4, 9, 11, 16, 25};
		BufferedImage sheet = new BufferedImage(1290, 860, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = sheet.createGraphics();
		for (int i = 0; i < away.length; i++) {
			hung(0, 1.5, 3 - away[i], 215, 20, 0, 0, Frame.SEVEN, true, null, null);
			Path p = shot("looks-11-far-" + i, 30, 0, 1.9, 3, 0, 1.5, 3 - away[i]);
			// Cut out the drone: smaller the further it is, shown at the same size.
			BufferedImage img = read(p);
			int cut = Math.max(16, (int) (900 / away[i] / 1.4));
			cut = Math.min(cut, 700);
			g.drawImage(img.getSubimage(640 - cut / 2, 360 - cut / 2, cut, cut), (i % 3) * 430, (i / 3) * 430, 425, 425, null);
			p.toFile().delete();
			clear();
		}
		g.dispose();
		write(sheet, "looks-11-near-and-far");
	}

	// ------------------------------------------------------------------ items

	private void items() {
		command("gamemode creative @a");
		command("tp @a %d.5 %d %d.5 180 0", X, Y, Z + 4);
		for (String view : new String[] {"hand", "third", "front"}) {
			ctx.runOnClient(mc -> mc.options.setCameraType(view.equals("hand") ? CameraType.FIRST_PERSON
				: view.equals("third") ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT));
			boolean hand = view.equals("hand");
			int cols = 5;
			int w = hand ? 380 : 300;
			int h = hand ? 260 : 300;
			BufferedImage sheet = new BufferedImage(cols * w, (ITEMS.length + cols - 1) / cols * h, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = sheet.createGraphics();
			for (int i = 0; i < ITEMS.length; i++) {
				command("item replace entity @a weapon.mainhand with blockflight:%s", ITEMS[i]);
				ctx.waitTicks(i == 0 ? 30 : 10);
				Path p = picture("looks-tmp", 960, 540);
				BufferedImage img = read(p);
				int cw = hand ? 460 : 260;
				int ch = cw * h / w;
				int cx = hand ? 960 - cw : 480 - cw / 2;
				int cy = hand ? 540 - ch - 20 : 270 - ch / 2 + 10;
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				g.drawImage(img.getSubimage(cx, cy, cw, ch), i % cols * w, i / cols * h, w - 3, h - 3, null);
				p.toFile().delete();
			}
			g.dispose();
			write(sheet, "looks-12-items-" + view);
		}
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

		// The ones worth a closer look, in the hand.
		for (String item : new String[] {"radio", "drone[blockflight:battery_charge=1.0f]", "lipo_battery", "goggles", "handheld_jammer", "radar_map", "interceptor_missile", "drone_interceptor", "direction_finder", "drone_crew"}) {
			if (ITEMS != ALL_ITEMS && !List.of(ITEMS).contains(item)) continue;
			command("item replace entity @a weapon.mainhand with blockflight:%s", item);
			ctx.waitTicks(12);
			picture("looks-13-hand-" + item.replaceAll("\\[.*", ""), 1280, 720);
		}
		command("item replace entity @a weapon.mainhand with blockflight:handheld_jammer");
		ctx.waitTicks(12);
		ctx.getInput().holdKey(options -> options.keyUse);
		ctx.waitTicks(30);
		picture("looks-13b-jamming", 1280, 720);
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		ctx.waitTicks(3);
		picture("looks-13c-jamming-third", 1280, 720);
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		ctx.getInput().releaseKey(options -> options.keyUse);
		command("item replace entity @a weapon.mainhand with air");

		// In item frames on a wall, and lying on the ground.
		command("fill %d %d %d %d %d %d white_concrete", X - 4, Y, Z - 6, X + 4, Y + 5, Z - 6);
		for (int i = 0; i < ITEMS.length; i++) {
			String item = ITEMS[i];
			int at = item.indexOf('[');
			String id = at < 0 ? item : item.substring(0, at);
			String components = at < 0 ? "" : ",components:{" + item.substring(at + 1, item.length() - 1)
				.replaceAll("(blockflight:[a-z_]+)=", "\"$1\":") + "}";
			command("summon minecraft:item_frame %d %d %d {Facing:3b,Fixed:1b,Item:{id:\"blockflight:%s\",count:1%s}}", X - 2 + i % 5, Y + 5 - i / 5, Z - 5, id, components);
			command("summon minecraft:item %.2f %d %.2f {PickupDelay:32767,Age:-32768,Item:{id:\"blockflight:%s\",count:1%s}}", X - 1.7 + 1.1 * (i % 5), Y, Z - 0.5 + 1.0 * (i / 5), id,
				components);
		}
		ctx.waitTicks(40);
		shot("looks-14-frames-on-a-wall", 50, 0, 2.5, 0.6, 0, 2.5, -5);
		shot("looks-15-on-the-ground", 45, 0.5, 4.4, 6.6, 0.5, 0, 1.4);
		command("kill @e[type=item_frame]");
		command("kill @e[type=item]");
		// On shelves, three to each.
		for (int i = 0; i < ITEMS.length; i += 3) {
			StringBuilder on = new StringBuilder();
			for (int k = 0; k < 3 && i + k < ITEMS.length; k++) {
				String id = ITEMS[i + k].replaceAll("\\[.*", "");
				on.append(k > 0 ? "," : "").append("{Slot:").append(k).append("b,id:\"blockflight:").append(id).append("\",count:1}");
			}
			command("setblock %d %d %d oak_shelf[facing=south]{Items:[%s]}", X - 1 + i / 3 % 3, Y + 3 - i / 9, Z - 5, on);
		}
		ctx.waitTicks(20);
		shot("looks-15b-shelves", 50, 0, 2.6, -1.4, 0, 2.6, -5);
		command("fill %d %d %d %d %d %d air", X - 4, Y, Z - 6, X + 4, Y + 5, Z - 5);
	}

	private void worn() {
		command("gamemode creative @a");
		command("tp @a %d.5 %d %d.5 180 0", X, Y, Z + 4);
		command("item replace entity @a armor.head with blockflight:goggles");
		command("item replace entity @a weapon.mainhand with blockflight:radio");
		hud(true);
		for (CameraType view : new CameraType[] {CameraType.THIRD_PERSON_FRONT, CameraType.THIRD_PERSON_BACK}) {
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(view);
				mc.options.fov().set(30);
				mc.player.setYRot(180);
				mc.player.setXRot(5);
			});
			ctx.waitTicks(12);
			picture("looks-16-goggles-" + (view == CameraType.THIRD_PERSON_FRONT ? "front" : "back"), 1280, 720);
		}
		ctx.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.options.fov().set(70);
		});
		// On someone else, from the side.
		command("summon minecraft:armor_stand %d.5 %d %d.5 {Rotation:[200f],ShowArms:1b,equipment:{head:{id:\"blockflight:goggles\",count:1},mainhand:{id:\"blockflight:radio\",count:1}}}",
			X, Y, Z);
		ctx.waitTicks(10);
		shot("looks-16b-goggles-side", 30, 1.6, 1.9, 1.5, 0, 1.55, 0);
		command("kill @e[type=armor_stand]");
		command("item replace entity @a armor.head with air");
		command("item replace entity @a weapon.mainhand with air");
	}

	/** The mod's creative tab at several GUI scales. */
	private void slots() {
		command("gamemode creative @a");
		ctx.waitTicks(5);
		for (int scale : new int[] {2, 3, 4, 6}) {
			window(scale == 6 ? 2560 : 1280, scale == 6 ? 1440 : 960);
			ctx.runOnClient(mc -> mc.options.guiScale().set(scale));
			ctx.setScreen(() -> {
				var mc = net.minecraft.client.Minecraft.getInstance();
				return new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.level().enabledFeatures(), false);
			});
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> selectTab(net.blockflight.client.render.Gfx.screen()));
			ctx.waitTicks(3);
			ctx.takeScreenshot(TestScreenshotOptions.of("looks-17-slots-" + scale).disableCounterPrefix());
			ctx.setScreen(() -> null);
		}
		ctx.runOnClient(mc -> mc.options.guiScale().set(0));
		window(854, 480);
	}

	private void window(int w, int h) {
		ctx.runOnClient(mc -> mc.getWindow().setWindowed(w, h));
		ctx.waitTicks(5);
	}

	/** The mod's tab in the creative inventory, whatever page the loader put it on. */
	private static void selectTab(net.minecraft.client.gui.screens.Screen screen) {
		//? if >=26.1 {
		var pages = (net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen) screen;
		pages.switchToPage(pages.getPage(net.blockflight.registry.ModTabs.MAIN));
		pages.setSelectedTab(net.blockflight.registry.ModTabs.MAIN);
		//?} else {
		/*var pages = (net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen) screen;
		pages.switchToPage(pages.getPage(net.blockflight.registry.ModTabs.MAIN));
		pages.setSelectedItemGroup(net.blockflight.registry.ModTabs.MAIN);
		*///?}
	}

	// ------------------------------------------------------------------ blocks

	private void blocks() {
		// Their fronts are to the north, so that's where the camera is: on its right is what's further west.
		String[] blocks = {"drone_jammer[powered=false]", "drone_jammer[powered=true]", "drone_radar[powered=false]", "drone_radar[powered=true]",
			"radar_screen[facing=north]", "drone_alarm[powered=false]", "drone_alarm[powered=true]"};
		int[] at = {5, 3, 1, -1, -3, -5, -7};
		for (int i = 0; i < blocks.length; i++) command("setblock %d %d %d blockflight:%s replace", X + at[i], Y, Z, blocks[i]);
		command("setblock %d %d %d redstone_block", X - 7, Y - 1, Z);
		// On top of a jammer: what the training range puts there.
		command("setblock %d %d %d blockflight:drone_jammer", X + 5, Y, Z + 3);
		command("setblock %d %d %d lightning_rod", X + 5, Y + 1, Z + 3);
		command("setblock %d %d %d blockflight:drone_jammer", X + 3, Y, Z + 3);
		command("setblock %d %d %d blockflight:drone_radar", X + 3, Y + 1, Z + 3);
		// Interceptors: a full one that's switched on, and one with two missiles from the side.
		command("setblock %d %d %d redstone_block", X - 1, Y - 1, Z + 3);
		for (String half : new String[] {"lower", "upper"}) {
			int up = half.equals("upper") ? 1 : 0;
			command("setblock %d %d %d blockflight:drone_interceptor[half=%s,facing=north,missiles=4]", X - 1, Y + up, Z + 3, half);
			command("setblock %d %d %d blockflight:drone_interceptor[half=%s,facing=west,missiles=2]", X - 4, Y + up, Z + 3, half);
		}
		ctx.waitTicks(20);
		shot("looks-18-blocks", 50, -1, 3.0, -7.5, -1, 0.4, 0);
		shot("looks-18b-jammer", 35, 3.2, 1.7, -2.6, 4, 0.6, 0);
		shot("looks-18c-radar", 35, -0.6, 1.6, -2.4, 0, 0.55, 0);
		shot("looks-18d-screen", 35, -2.4, 1.3, -2.0, -3, 0.5, 0);
		shot("looks-18e-alarm", 35, -6.0, 1.5, -2.4, -6, 0.4, 0);
		ctx.waitTicks(5);
		shot("looks-18e-alarm-later", 35, -6.0, 1.5, -2.4, -6, 0.4, 0);
		shot("looks-18f-on-top", 40, 2.6, 2.6, -0.6, 4, 1.0, 3);
		shot("looks-18g-behind", 50, 0, 3.0, 7.5, 0, 0.4, 0);
		shot("looks-18h-interceptors", 45, -3.4, 2.6, -0.9, -2.4, 1.0, 3);
		shot("looks-18i-interceptors-behind", 45, -0.6, 2.4, 6.6, -2.4, 1.0, 3);
		command("time set midnight");
		ctx.waitTicks(10);
		shot("looks-19-blocks-at-night", 50, -1, 3.0, -7.5, -1, 0.4, 0);
		drone(0.3, 0, -3, 200, Frame.FIVE, true, null, null);
		ctx.waitTicks(30);
		shot("looks-19b-drone-at-night", 30, 0.3, 0.45, -3.9, 0.3, 0.05, -3);
		clear();
		command("time set noon");
		command("fill %d %d %d %d %d %d air", X - 8, Y, Z - 4, X + 8, Y + 3, Z + 4);
		command("setblock %d %d %d smooth_stone", X - 7, Y - 1, Z);
		command("setblock %d %d %d smooth_stone", X - 1, Y - 1, Z + 3);
	}

	/** How long the game takes to draw twenty drones, close by and further away (without a graphics card here, so this includes filling the pixels). */
	private void cost() {
		//? if >=26.1 {
		double[] ms = new double[3];
		int limit = ctx.computeOnClient(mc -> mc.options.framerateLimit().get());
		ctx.runOnClient(mc -> {
			mc.options.framerateLimit().set(260); // unlimited
			mc.options.enableVsync().set(false);
		});
		for (int round = 0; round < 3; round++) {
			for (int i = 0; i < 20 && round > 0; i++) {
				hung(-2 + i % 5, 1 + i / 5 * 0.6, round == 1 ? -1.5 : -12, 200 + 7 * i, 5, 3, 0.4F, Frame.values()[i % 4], true, null, null);
			}
			shot("looks-tmp", 70, 0, 1.6, 3, 0, 1.6, -1.5).toFile().delete();
			ms[round] = ctx.computeOnClient(mc -> {
				long best = Long.MAX_VALUE;
				for (int batch = 0; batch < 12; batch++) {
					long t = System.nanoTime();
					for (int i = 0; i < 10; i++) mc.renderFrame(true);
					best = Math.min(best, System.nanoTime() - t);
				}
				return best / 10 / 1e6;
			});
			clear();
		}
		System.out.printf(Locale.ROOT, "[blockflight-test] a frame without drones %.2f ms; each of 20 drones 4.5 blocks away %.3f ms, 15 blocks away %.3f ms%n",
			ms[0], (ms[1] - ms[0]) / 20, (ms[2] - ms[0]) / 20);
		ctx.runOnClient(mc -> mc.options.framerateLimit().set(limit));
		//?}
	}

	// ------------------------------------------------------------------ pictures

	private static BufferedImage read(Path p) {
		try {
			return ImageIO.read(p.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void write(BufferedImage img, String name) {
		Path folder = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("screenshots"));
		try {
			ImageIO.write(img, "png", folder.resolve(name + ".png").toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
