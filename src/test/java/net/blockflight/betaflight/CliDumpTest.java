package net.blockflight.betaflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.osd.Placement;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.RateType;
import net.blockflight.physics.Rates;
import org.junit.jupiter.api.Test;

/** The texts are put together the way Betaflight's cli.c prints them in the versions they say they're from. */
class CliDumpTest {
	/** A place as Betaflight stores it (osd.h, OSD_POS), shown in these OSD profiles. */
	private static int pos(int x, int y, int... profiles) {
		int p = x & 31 | x << 5 & 1 << 10 | (y & 31) << 5;
		for (int profile : profiles) p |= 1 << 10 + profile;
		return p;
	}

	private static String start(String header) {
		return """

			# diff all

			# version
			%s
			# config rev: 8d6c2a1

			# start the command batch
			batch start

			# reset configuration to default settings
			defaults nosave

			board_name SPEEDYBEEF7V3
			manufacturer_id SPBE
			mcu_id 003a00413438510d34313630
			signature\s

			""".formatted(header);
	}

	private static final String V4_5 = "# Betaflight / STM32F7X2 (S7X2) 4.5.2 Mar 14 2025 / 08:42:54 (024f8e13d) MSP API: 1.46";

	/** diff all of 4.5.2: a digital 5", with the second of its rate profiles in use. */
	private static final String DIFF_4_5 = start(V4_5) + """
		# name: Apex "5

		# feature
		feature -RX_PARALLEL_PWM
		feature GPS

		# serial
		serial 1 64 115200 57600 0 115200

		# aux
		aux 0 0 0 1700 2100 0 0
		aux 1 1 1 900 1300 0 0

		# vtxtable
		vtxtable bands 6
		vtxtable channels 8
		vtxtable band 1 BOSCAM_A A FACTORY 5865 5845 5825 5805 5785 5765 5745 5725
		vtxtable band 5 RACEBAND R FACTORY 5658 5695 5732 5769 5806 5843 5880 5917

		# master
		set dyn_notch_count = 1
		set dshot_idle_value = 700
		set osd_units = IMPERIAL
		set osd_vbat_pos = %d
		set osd_link_quality_pos = %d
		set osd_rssi_pos = %d
		set osd_tim_1_pos = %d
		set osd_tim_2_pos = %d
		set osd_flymode_pos = %d
		set osd_core_temp_pos = %d
		set osd_mah_drawn_pos = %d
		set osd_crosshairs_pos = %d
		set osd_warnings_pos = %d
		set vtx_band = 5
		set vtx_channel = 3
		set craft_name = Apex "5

		profile 0

		# profile 0
		set p_pitch = 52
		set angle_limit = 45

		profile 1

		profile 2

		profile 3

		# restore original profile selection
		profile 0

		rateprofile 0

		# rateprofile 0
		set rates_type = BETAFLIGHT
		set roll_rc_rate = 110
		set pitch_rc_rate = 110
		set yaw_rc_rate = 100
		set roll_srate = 75
		set pitch_srate = 75

		rateprofile 1

		# rateprofile 1
		set rateprofile_name = RACE
		set thr_mid = 35
		set thr_expo = 20
		set roll_rc_rate = 20
		set roll_expo = 54
		set pitch_expo = 54
		set yaw_srate = 60
		set throttle_limit_type = SCALE
		set throttle_limit_percent = 80

		rateprofile 2

		rateprofile 3

		# restore original rateprofile selection
		rateprofile 1

		# save configuration
		save
		#\s
		""".formatted(pos(1, 18, 1), pos(45, 18, 1), pos(3, 2, 2), pos(44, 1, 1), pos(44, 2, 1), pos(24, 17, 1), pos(1, 1, 1), pos(1, 17, 1), pos(24, 9, 1), pos(20, 13, 1, 2, 3));

	private static DroneProfile rates(CliDump d, int profile) {
		DroneProfile p = new DroneProfile();
		d.applyRates(p, profile);
		return p;
	}

	private static void axis(double a, double b, double c, net.blockflight.physics.AxisRates r) {
		assertEquals(a, r.a, 1e-9);
		assertEquals(b, r.b, 1e-9);
		assertEquals(c, r.c, 1e-9);
	}

	@Test
	void whatItIs() {
		CliDump d = CliDump.parse(DIFF_4_5);
		assertNull(d.problem());
		assertEquals("4.5.2", d.version());
		assertEquals("Apex \"5", d.craftName());
		assertEquals(List.of(0, 1, 2, 3), d.rateProfiles());
		assertEquals(1, d.activeRateProfile());
		assertEquals("RACE", d.rateProfileName(1));
		assertEquals("", d.rateProfileName(0));
		assertEquals(2, d.videoChannel(), "R3");
	}

	@Test
	void ratesWithDefaultsLeftOut() {
		DroneProfile p = rates(CliDump.parse(DIFF_4_5), 1);
		assertEquals(RateType.ACTUAL, p.rateType);
		axis(200, 670, 0.54, p.rollRates);
		axis(70, 670, 0.54, p.pitchRates); // 7 and 67 are the defaults since 4.3
		axis(70, 600, 0, p.yawRates);
		assertEquals(0.35, p.throttleMid, 1e-9);
		assertEquals(0.20, p.throttleExpo, 1e-9);
		assertEquals(0.80, p.throttleLimit, 1e-9);
		assertEquals(-1, p.throttleHover, "4.5 has the older curve");
		assertEquals(45, p.maxAngle, 1e-9);
		assertEquals(0.07, p.idleThrottle, 1e-9);

		p = rates(CliDump.parse(DIFF_4_5), 0);
		assertEquals(RateType.BETAFLIGHT, p.rateType);
		axis(1.10, 0.75, 0, p.rollRates);
		axis(1.00, 0.67, 0, p.yawRates);
		assertEquals(1, p.throttleLimit, 1e-9);

		// One where nothing was changed at all.
		p = rates(CliDump.parse(DIFF_4_5), 3);
		assertEquals(RateType.ACTUAL, p.rateType);
		axis(70, 670, 0, p.yawRates);
	}

	@Test
	void onlyTheRatesChange() {
		DroneProfile p = new DroneProfile();
		p.cameraAngle = 42;
		p.fov = 123;
		p.massGrams = 777;
		CliDump.parse(DIFF_4_5).applyRates(p, 1);
		assertEquals(42, p.cameraAngle);
		assertEquals(123, p.fov);
		assertEquals(777, p.massGrams);
	}

	@Test
	void osdOfADigitalQuad() {
		CliDump d = CliDump.parse(DIFF_4_5);
		assertTrue(d.hasOsd());
		assertTrue(d.osdIsHd(), "something is at column 45");
		OsdConfig c = new OsdConfig();
		Placement range = c.placement(OsdElement.RANGE);
		double rangeX = range.x;
		c.color = 0x123456;
		d.applyOsd(c);
		assertFalse(c.metric);
		assertEquals(0x123456, c.color);
		// Column 1 of 53, row 18 of 20.
		Placement battery = c.placement(OsdElement.BATTERY);
		assertTrue(battery.enabled);
		assertEquals(0.01 + 0.98 / 53, battery.x, 1e-9);
		assertEquals(18.5 / 20 - 0.017, battery.y, 1e-9);
		// Ours is lined up on the right: where its five characters end.
		Placement lq = c.placement(OsdElement.LINK_QUALITY);
		assertEquals(0.01 + 0.98 * 50 / 53, lq.x, 1e-9);
		// The flight time, not the other timer.
		assertEquals(2.5 / 20 - 0.017, c.placement(OsdElement.TIMER).y, 1e-9);
		// Hidden on the quad, or only in another OSD profile.
		assertFalse(c.placement(OsdElement.SPEED).enabled);
		assertFalse(c.placement(OsdElement.ALTITUDE).enabled);
		assertFalse(c.placement(OsdElement.STICKS).enabled);
		assertEquals(OsdConfig.CrosshairStyle.BETAFLIGHT, c.crosshair);
		assertEquals(OsdConfig.HorizonStyle.OFF, c.horizon);
		assertFalse(c.perCellVoltage);
		// Betaflight doesn't have it. The timer is where it was, so it has gone a little up or down.
		assertTrue(range.enabled);
		assertEquals(rangeX, c.placement(OsdElement.RANGE).x);
		assertTrue(Math.abs(range.y - 0.08) > 0.01 && Math.abs(range.y - 0.08) < 0.12, "the range display is at " + range.y);
		// vbat, link quality, timer 2, flight mode, mAh, crosshair, warnings
		assertEquals(7, d.osdElements());
		assertEquals(List.of("OSD: core temp, tim 1", "PIDs, filters, modes"), d.leftOut(1));
	}

	@Test
	void analogOsd() {
		String text = start("# Betaflight / STM32F405 (S405) 4.4.3 Nov 15 2023 / 07:10:11 (738127e7e) MSP API: 1.45") + """
			# master
			set osd_avg_cell_voltage_pos = %d
			set osd_ah_pos = %d
			set osd_ah_sbar_pos = %d
			set osd_home_dir_pos = %d
			set osd_home_dist_pos = %d
			set osd_stick_overlay_left_pos = %d
			set osd_stick_overlay_right_pos = %d
			set osd_profile = 2
			""".formatted(pos(12, 15, 2), pos(14, 2, 2), pos(14, 6, 1), pos(14, 1, 2), pos(17, 1, 2), pos(1, 9, 2), pos(22, 9, 2));
		CliDump d = CliDump.parse(text);
		assertFalse(d.osdIsHd());
		OsdConfig c = new OsdConfig();
		c.crosshair = OsdConfig.CrosshairStyle.DOT;
		c.horizon = OsdConfig.HorizonStyle.LADDER;
		c.horizonSidebars = true;
		d.applyOsd(c);
		assertTrue(c.metric, "metres are the default");
		assertTrue(c.perCellVoltage);
		assertEquals(15.5 / 16 - 0.017, c.placement(OsdElement.BATTERY).y, 1e-9);
		assertEquals(OsdConfig.HorizonStyle.LADDER, c.horizon, "whoever has one keeps the kind they've chosen");
		assertFalse(c.horizonSidebars, "only in OSD profile 1");
		assertEquals(OsdConfig.CrosshairStyle.NONE, c.crosshair);
		assertEquals(0.01 + 0.98 * 14.5 / 30, c.placement(OsdElement.HOME).x, 1e-9);
		// In the middle between the two.
		assertTrue(c.placement(OsdElement.STICKS).enabled);
		assertEquals(0.01 + 0.98 * 15 / 30, c.placement(OsdElement.STICKS).x, 1e-9);
		// Nothing else is shown there, but the warnings also say why it doesn't arm.
		assertTrue(c.placement(OsdElement.WARNINGS).enabled);
		assertFalse(c.placement(OsdElement.FLIGHT_MODE).enabled);
		// The home arrow has the distance beside it, so that's both of them.
		assertEquals(6, d.osdElements());
		assertEquals(List.of("PIDs, filters, modes"), d.leftOut(0));
	}

	@Test
	void ntscHasFewerRowsAndHdCanSayHowMany() {
		String ntsc = V4_5 + "\nset vcd_video_system = NTSC\nset osd_vbat_pos = " + pos(1, 12, 1);
		OsdConfig c = new OsdConfig();
		CliDump.parse(ntsc).applyOsd(c);
		assertEquals(12.5 / 13 - 0.017, c.placement(OsdElement.BATTERY).y, 1e-9);
		String hd = V4_5 + "\nset osd_canvas_width = 60\nset osd_canvas_height = 22\nset osd_vbat_pos = " + pos(30, 11, 1);
		CliDump.parse(hd).applyOsd(c);
		assertEquals(0.01 + 0.98 * 0.5, c.placement(OsdElement.BATTERY).x, 1e-9);
		assertEquals(11.5 / 22 - 0.017, c.placement(OsdElement.BATTERY).y, 1e-9);
	}

	@Test
	void everythingStaysOnThePicture() {
		for (int x = 0; x < 64; x++) {
			for (int y = 0; y < 32; y++) {
				StringBuilder s = new StringBuilder(V4_5).append('\n');
				for (String e : List.of("vbat", "altitude", "compass_bar", "warnings", "stick_overlay_left", "stick_overlay_right")) {
					s.append("set osd_").append(e).append("_pos = ").append(pos(x, y, 1)).append('\n');
				}
				OsdConfig c = new OsdConfig();
				CliDump.parse(s.toString()).applyOsd(c);
				for (OsdElement e : OsdElement.values()) {
					Placement p = c.placement(e);
					assertTrue(p.x >= 0 && p.x <= 1 && p.y >= 0 && p.y <= 0.97, e + " at " + p.x + ", " + p.y);
				}
			}
		}
	}

	/** Up to 4.2 the default was another kind of rates, and an angle of 55 up to 4.4. */
	@Test
	void olderDefaults() {
		String text = start("# Betaflight / STM32F411 (S411) 4.2.11 Nov  9 2021 / 20:29:27 (948ba6339) MSP API: 1.43").replace("# config rev: 8d6c2a1\n", "") + """
			# master
			set name = WHOOP

			profile 0

			rateprofile 0

			# rateprofile 0
			set roll_srate = 80
			""";
		CliDump d = CliDump.parse(text);
		assertEquals("WHOOP", d.craftName());
		DroneProfile p = rates(d, 0);
		assertEquals(RateType.BETAFLIGHT, p.rateType);
		axis(1.0, 0.80, 0, p.rollRates);
		axis(1.0, 0.70, 0, p.yawRates);
		assertEquals(55, p.maxAngle);
		assertEquals(0.055, p.idleThrottle, 1e-9);
		assertFalse(d.hasOsd());
		assertEquals(-1, d.videoChannel());

		d = CliDump.parse("# Betaflight / STM32F7X2 (S7X2) 4.3.2 Mar  6 2023 / 09:27:24 (60c9521) MSP API: 1.44\nprofile 1\nset level_limit = 50\nprofile 0\nset level_limit = 70\nprofile 1");
		assertEquals(RateType.ACTUAL, rates(d, 0).rateType);
		assertEquals(50, rates(d, 0).maxAngle, "the PID profile in use is the last one named");
	}

	/** 2025.12 renamed the idle speed and has a throttle curve with a hover point. */
	@Test
	void newestVersion() {
		String text = start("# Betaflight / AT32F435G (AT4G) 2025.12.2 Dec 20 2025 / 10:01:22 (a1b2c3d4e) MSP API: 1.47") + """
			# master
			set motor_idle = 450
			rateprofile 0
			set thr_mid = 40
			set thr_hover = 30
			set thr_expo = 50
			""";
		CliDump d = CliDump.parse(text);
		assertEquals("2025.12.2", d.version());
		DroneProfile p = rates(d, 0);
		assertEquals(0.30, p.throttleHover, 1e-9);
		assertEquals(0.045, p.idleThrottle, 1e-9);
		assertEquals(60, p.maxAngle);
		// Also where the hover point is at its default.
		assertEquals(0.5, rates(CliDump.parse(text.replace("set thr_hover = 30\n", "")), 0).throttleHover, 1e-9);
	}

	/** dump prints everything, and only the profiles in use. */
	@Test
	void dump() {
		String text = V4_5 + """

			board_name MATEKF722
			# master
			set osd_units = METRIC
			set osd_vbat_pos = %d
			set osd_altitude_pos = %d
			set throttle_boost = 5
			profile 2
			set angle_limit = 60
			rateprofile 2
			set rateprofile_name = -
			set thr_mid = 50
			set thr_expo = 0
			set rates_type = QUICK
			set quickrates_rc_expo = ON
			set roll_rc_rate = 120
			set roll_expo = 10
			set roll_srate = 90
			set throttle_limit_type = CLIP
			set throttle_limit_percent = 70
			set roll_rate_limit = 1998
			set yaw_rate_limit = 500
			""".formatted(pos(1, 1, 1), pos(1, 2));
		CliDump d = CliDump.parse(text);
		assertEquals(List.of(2), d.rateProfiles());
		assertEquals(2, d.activeRateProfile());
		assertEquals("", d.rateProfileName(2));
		DroneProfile p = rates(d, 2);
		assertEquals(RateType.QUICK, p.rateType);
		axis(1.2, 900, 0.10, p.rollRates);
		assertEquals(1, p.throttleLimit, "CLIP isn't what our limit does");
		assertEquals(List.of("throttle limit CLIP 70% (only SCALE)", "quickrates_rc_expo", "yaw rate limit 500", "PIDs, filters, modes"), d.leftOut(2));
	}

	@Test
	void otherVideoBands() {
		assertEquals(-1, CliDump.parse(V4_5 + "\nset vtx_band = 1\nset vtx_channel = 3").videoChannel());
		assertEquals(6, CliDump.parse(V4_5 + "\nset vtx_band = 5\nset vtx_channel = 7").videoChannel());
		String table = "\nvtxtable band 2 RACEBAND R CUSTOM 5658 5695 5732 5769 5806 5843 5880 5917\nvtxtable band 5 LOWRACE L CUSTOM 5333 5373 5413 5453 5493 5533 5573 5613";
		assertEquals(0, CliDump.parse(V4_5 + table + "\nset vtx_band = 2\nset vtx_channel = 1").videoChannel());
		assertEquals(-1, CliDump.parse(V4_5 + table + "\nset vtx_band = 5\nset vtx_channel = 1").videoChannel());
	}

	@Test
	void windowsLinesAndOnlyAPart() {
		CliDump d = CliDump.parse(DIFF_4_5.replace("\n", "\r\n"));
		axis(200, 670, 0.54, rates(d, 1).rollRates);
		assertEquals("Apex \"5", d.craftName());
		// Just the lines with the rates.
		d = CliDump.parse("  set rates_type = KISS\n set roll_rc_rate = 90\n SET ROLL_SRATE=65\n");
		assertNull(d.problem());
		assertEquals("", d.version());
		DroneProfile p = rates(d, d.activeRateProfile());
		assertEquals(RateType.KISS, p.rateType);
		axis(0.90, 0.65, 0, p.rollRates);
		assertFalse(d.hasOsd());
	}

	@Test
	void whatCantBeRead() {
		assertNotNull(CliDump.parse("").problem());
		assertNotNull(CliDump.parse("hello\nworld # name").problem());
		assertTrue(CliDump.parse("# INAV/MATEKF405SE 7.1.2 Jun 12 2024 / 10:23:45 (4e1e59eb)\nset osd_units = METRIC").problem().contains("INAV"));
		assertTrue(CliDump.parse("# EmuFlight / STM32F7X2 (S7X2) 0.4.1 Oct 31 2022 / 12:00:00 (abcdef12) MSP API: 1.54").problem().contains("EmuFlight"));
		assertTrue(CliDump.parse("# Betaflight / STM32F405 (S405) 3.5.7 Mar 15 2019 / 12:44:34 (877d02c4d) MSP API: 1.40").problem().contains("3.5.7"));
		// Nonsense values are as good as none.
		DroneProfile p = rates(CliDump.parse(V4_5 + "\nset roll_rc_rate = lots\nset thr_mid = 99999\nset rates_type = NEW\nset throttle_limit_type = SCALE\nset throttle_limit_percent = -4"), 0);
		assertEquals(RateType.ACTUAL, p.rateType);
		axis(70, 670, 0, p.rollRates);
		assertEquals(0.95, p.throttleMid, 1e-9);
		assertEquals(0.25, p.throttleLimit, 1e-9, "the lowest that Betaflight has");
	}

	/** What we write for the CLI is read back as the same profile, for every kind of rates. */
	@Test
	void thereAndBack() {
		for (RateType t : RateType.values()) {
			DroneProfile p = new DroneProfile();
			p.name = "My\n5\"";
			p.setRateType(t);
			p.yawRates.b = t.degreesB ? 450 : 0.55;
			p.throttleMid = 0.42;
			p.throttleExpo = 0.15;
			p.throttleLimit = 0.9;
			p.throttleHover = t == RateType.QUICK ? 0.33 : -1;
			String cli = CliDump.rates(p);
			assertTrue(cli.startsWith("# Rates and throttle of My 5\", from Blockflight\nset rates_type = " + t.name() + "\n"), cli);
			assertFalse(cli.contains("\nsave"), "that's for the pilot to say");
			DroneProfile q = rates(CliDump.parse(cli), 0);
			assertEquals(t, q.rateType);
			for (double x = -1; x <= 1; x += 0.05) {
				assertEquals(Rates.rate(t, p.rollRates, x), Rates.rate(t, q.rollRates, x), 1e-6);
				assertEquals(Rates.rate(t, p.yawRates, x), Rates.rate(t, q.yawRates, x), 1e-6);
			}
			assertEquals(p.throttleMid, q.throttleMid, 1e-9);
			assertEquals(p.throttleExpo, q.throttleExpo, 1e-9);
			assertEquals(p.throttleLimit, q.throttleLimit, 1e-9);
			assertEquals(p.throttleHover, q.throttleHover, 1e-9);
		}
	}
}
