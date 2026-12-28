package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.sticks;

import java.nio.file.Files;
import java.nio.file.Path;
import net.blockflight.betaflight.CliDump;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.BetaflightImportScreen;
import net.blockflight.client.screen.OsdSettingsScreen;
import net.blockflight.client.screen.ProfilesScreen;
import net.blockflight.client.screen.RatesScreen;
import net.blockflight.client.session.FpvSession;
import net.blockflight.config.Json;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.RateType;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/** The settings of a real quad: out of the clipboard, through the screen, into a profile, the OSD and the flight, and the rates back into the clipboard. */
final class ImportTest extends TestSite {
	private static final int[][] SIZES = {{320, 240}, {427, 240}, {1920, 1080}};
	private static final String NAME = "Apex 5";
	/** As 4.5.2 prints it. The places: vbat 1/18, link quality 45/18, timer 44/2, flight mode 24/17, altitude 45/10, speed 1/10, crosshair, horizon, warnings 20/13. */
	private static final String DIFF = """
		# version
		# Betaflight / STM32F7X2 (S7X2) 4.5.2 Mar 14 2025 / 08:42:54 (024f8e13d) MSP API: 1.46
		# start the command batch
		batch start
		# name: Apex 5
		# master
		set osd_units = IMPERIAL
		set osd_vbat_pos = 2625
		set osd_link_quality_pos = 3661
		set osd_tim_2_pos = 3148
		set osd_flymode_pos = 2616
		set osd_altitude_pos = 3405
		set osd_gps_speed_pos = 2369
		set osd_core_temp_pos = 2081
		set osd_crosshairs_pos = 2360
		set osd_ah_pos = 2232
		set osd_warnings_pos = 14772
		set vtx_band = 5
		set vtx_channel = 3
		profile 0
		set angle_limit = 45
		rateprofile 0
		set rates_type = BETAFLIGHT
		set roll_srate = 75
		rateprofile 1
		set rateprofile_name = RACE
		set thr_mid = 35
		set thr_expo = 20
		set roll_rc_rate = 20
		set roll_srate = 90
		set roll_expo = 54
		# restore original rateprofile selection
		rateprofile 1
		# save configuration
		save
		""";

	private ImportTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2500, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new ImportTest(ctx, world).run();
	}

	@Override
	void test() {
		String profile = ctx.computeOnClient(mc -> ProfileStore.active().name);
		int channel = ctx.computeOnClient(mc -> ClientConfig.get().videoChannel);
		String osd = ctx.computeOnClient(mc -> Json.GSON.toJson(OsdStore.get()));
		try {
			screen();
			flight();
			wayBack();
		} finally {
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> {
				ProfileStore.all().stream().filter(p -> p.name.startsWith(NAME)).toList().forEach(p -> ProfileStore.delete(p, true));
				ProfileStore.select(profile);
				OsdConfig before = Json.GSON.fromJson(osd, OsdConfig.class).sanitize();
				Json.write(Json.dir().resolve("osd.json"), before);
				copy(before, OsdStore.get());
				ClientConfig.get().videoChannel = channel;
				ClientConfig.save();
			});
		}
	}

	private static void copy(OsdConfig from, OsdConfig to) {
		to.elements = from.elements;
		to.metric = from.metric;
		to.perCellVoltage = from.perCellVoltage;
		to.crosshair = from.crosshair;
		to.horizon = from.horizon;
		to.horizonSidebars = from.horizonSidebars;
	}

	private void clipboard(String text) {
		ctx.runOnClient(mc -> mc.keyboardHandler.setClipboard(text));
	}

	private boolean canImport() {
		return ctx.computeOnClient(mc -> Screens.button(Gfx.screen(), "Import").active);
	}

	private void fits() {
		ctx.runOnClient(mc -> Screens.fit(mc, SIZES));
	}

	private void screen() {
		ctx.setScreen(() -> new ProfilesScreen(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("100-profiles");
		fits();
		Screens.click(ctx, "Import from Betaflight");
		ctx.waitForScreen(BetaflightImportScreen.class);
		ctx.waitTicks(3);
		ctx.takeScreenshot("101-import-how");
		fits();
		assertTrue(!canImport(), "there's nothing to import yet");

		clipboard("Not what it should be");
		Screens.click(ctx, "Paste");
		ctx.waitTicks(2);
		assertTrue(!canImport(), "nor from this");
		ctx.takeScreenshot("101b-import-nonsense");

		clipboard(DIFF);
		Screens.click(ctx, "Paste");
		ctx.waitTicks(2);
		assertTrue(canImport(), "a diff can be imported");
		ctx.takeScreenshot("102-import");
		fits();
		// Its three switches off, one after the other: then there's nothing left to import.
		Screens.click(ctx, "Rates & throttle");
		Screens.click(ctx, "OSD layout");
		assertTrue(canImport(), "the video channel is left");
		Screens.click(ctx, "Video channel R3");
		assertTrue(!canImport(), "nothing is left");
		Screens.click(ctx, "Rates & throttle");
		Screens.click(ctx, "OSD layout");
		Screens.click(ctx, "Video channel R3");

		int before = ctx.computeOnClient(mc -> ProfileStore.all().size());
		double camera = ctx.computeOnClient(mc -> ProfileStore.active().cameraAngle);
		Screens.click(ctx, "Import");
		ctx.waitForScreen(ProfilesScreen.class);
		ctx.waitTicks(2);
		ctx.takeScreenshot("103-imported-profile");
		ctx.runOnClient(mc -> {
			DroneProfile p = ProfileStore.active();
			assertTrue(p.name.equals(NAME) && ProfileStore.all().size() == before + 1, "a new profile with the quad's name: " + p.name);
			assertTrue(p.rateType == RateType.ACTUAL && p.rollRates.a == 200 && p.rollRates.b == 900 && p.pitchRates.b == 670, "the rate profile that was in use: " + p.rateType);
			assertTrue(p.maxAngle == 45 && p.throttleMid == 0.35 && p.cameraAngle == camera, "and the rest");
			assertTrue(ClientConfig.get().videoChannel == 2, "R3: " + ClientConfig.get().videoChannel);
			assertTrue(!OsdStore.get().metric && !OsdStore.get().placement(OsdElement.THROTTLE).enabled && OsdStore.get().placement(OsdElement.TIMER).y < 0.12, "the OSD");
			Path saved = Json.dir().resolve("profiles").resolve("apex_5.json");
			assertTrue(Files.exists(saved) && Json.read(saved, DroneProfile.class).rollRates.b == 900, "saved");
			assertTrue(Json.read(Json.dir().resolve(OsdStore.BEFORE_IMPORT), OsdConfig.class).metric, "the layout before it is kept");
			assertTrue(!Json.read(Json.dir().resolve("osd.json"), OsdConfig.class).metric, "the new one is saved");
		});

		// Once more, the other rate profile and only the rates. The first one stays as it is.
		Screens.click(ctx, "Import from Betaflight");
		ctx.waitTicks(2);
		Screens.click(ctx, "Paste");
		Screens.click(ctx, "Rate profile");
		Screens.click(ctx, "OSD layout");
		Screens.click(ctx, "Import");
		ctx.waitForScreen(ProfilesScreen.class);
		ctx.runOnClient(mc -> {
			DroneProfile p = ProfileStore.active();
			assertTrue(p.name.equals(NAME + " 2") && p.rateType == RateType.BETAFLIGHT && p.rollRates.b == 0.75, "the first rate profile: " + p.name + " " + p.rateType);
			ProfileStore.select(NAME);
			assertTrue(ProfileStore.active().rollRates.b == 900, "nothing is overwritten");
		});
	}

	/** The rates are flown and the OSD is where it is on the quad. */
	private void flight() {
		ctx.setScreen(() -> new OsdSettingsScreen(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("104-imported-osd-settings");
		ctx.setScreen(() -> null);
		onServer((level, player) -> player.getInventory().setItem(8, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.RADIO)));
		world.getServer().runOnServer(srv -> FpvClientGameTest.spawnDrone(srv, at(0, 0, -3), net.blockflight.physics.Frame.FIVE, true, null, null));
		ctx.waitTicks(5);
		gogglesOn();
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().flightProfile().rollRates.b) == 900, "it flies with the imported rates");
		takeOff(at(0, 10, -8));
		ctx.waitTicks(4);
		ctx.takeScreenshot("105-imported-osd");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(1, 0, 0.2f, 0)));
		double fastest = 0;
		for (int i = 0; i < 12; i++) {
			ctx.waitTick();
			fastest = Math.max(fastest, ctx.computeOnClient(mc -> Math.toDegrees(Math.abs(FpvSession.get().state().omega.z))));
		}
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		say("full roll stick turns at %.0f deg/s", fastest);
		assertTrue(fastest > 860 && fastest < 940, "900 deg/s on the quad, here " + fastest);
		gogglesOff();
	}

	private void wayBack() {
		for (RateType t : RateType.values()) {
			ctx.runOnClient(mc -> {
				ProfileStore.active().setRateType(t);
				ProfileStore.active().throttleHover = t == RateType.QUICK ? 0.3 : -1;
			});
			ctx.setScreen(() -> new RatesScreen(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("106-rates-" + t.name().toLowerCase(java.util.Locale.ROOT));
		}
		ctx.runOnClient(mc -> {
			// Down to the last row, where the button is.
			Screen s = Gfx.screen();
			for (int i = 0; i < 40; i++) s.mouseScrolled(s.width / 2.0 - 100, s.height / 2.0, 0, -1);
		});
		ctx.waitTicks(2);
		Screens.click(ctx, "Copy these for Betaflight");
		ctx.waitTicks(2);
		ctx.takeScreenshot("107-rates-copied");
		ctx.runOnClient(mc -> {
			String cli = mc.keyboardHandler.getClipboard();
			assertTrue(cli.contains("set rates_type = QUICK\n") && cli.contains("set thr_hover = 30\n"), cli);
			assertTrue(CliDump.parse(cli).problem() == null, "and it can be read again");
			Screens.button(Gfx.screen(), "Copied");
		});
		ctx.setScreen(() -> null);
	}
}
