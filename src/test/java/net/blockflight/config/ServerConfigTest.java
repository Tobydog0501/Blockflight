package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

class ServerConfigTest {
	private static float cap(String json) {
		return ServerConfig.parse(json).kamikazeMaxExplosionPower;
	}

	@Test
	void untouchedOldBlastGetsTheFullRange() {
		// Written by 0.3.0/0.3.1: every field, no configVersion, the old default blast of 3.
		ServerConfig cfg = ServerConfig.parse("{\"quickDeploy\": \"ALWAYS\", \"kamikazeExplosionPower\": 3.0, \"kamikazeBreaksBlocks\": false}");
		assertEquals(ServerConfig.MAX_EXPLOSION_POWER, cfg.kamikazeMaxExplosionPower);
		assertEquals(ServerConfig.QuickDeploy.ALWAYS, cfg.quickDeploy);
		assertEquals(false, cfg.kamikazeBreaksBlocks);
		assertEquals(ServerConfig.CURRENT_VERSION, cfg.configVersion);
		// Written by 0.3.2/0.3.3 with the default of 6.
		assertEquals(ServerConfig.MAX_EXPLOSION_POWER, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 6.0}"));
		assertEquals(ServerConfig.MAX_EXPLOSION_POWER, cap("{}"));
	}

	@Test
	void chosenOldBlastBecomesTheCap() {
		assertEquals(4.0F, cap("{\"kamikazeExplosionPower\": 4.0}"));
		assertEquals(0.0F, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 0}"));
		// Once the file was on version 2, 3 was a deliberate choice.
		assertEquals(3.0F, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 3.0}"));
		assertEquals(50.0F, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 50}"));
		assertEquals(10.0F, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 10}"));
	}

	@Test
	void untouchedCapFromZeroThreeFourGoesToTheMax() {
		// 0.3.4 wrote version 3 with a default cap of 10; the Creative Kamikaze Drone now goes up to 500.
		assertEquals(500.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 10.0}"));
		assertEquals(7.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 7.0}"));
		assertEquals(0.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 0}"));
		// On version 3, 50 was a deliberate choice.
		assertEquals(50.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 50.0}"));
	}

	@Test
	void untouchedCapFromZeroThreeFiveGoesToTheMax() {
		// 0.3.5 wrote version 4 with a default cap of 50.
		assertEquals(500.0F, ServerConfig.MAX_EXPLOSION_POWER);
		assertEquals(500.0F, cap("{\"configVersion\": 4, \"kamikazeMaxExplosionPower\": 50.0}"));
		assertEquals(10.0F, cap("{\"configVersion\": 4, \"kamikazeMaxExplosionPower\": 10.0}"));
		assertEquals(7.0F, cap("{\"configVersion\": 4, \"kamikazeMaxExplosionPower\": 7.0}"));
		assertEquals(0.0F, cap("{\"configVersion\": 4, \"kamikazeMaxExplosionPower\": 0}"));
		// Once on version 5, 50 and 10 are deliberate choices.
		assertEquals(50.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": 50.0}"));
		assertEquals(10.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": 10.0}"));
	}

	@Test
	void capIsClampedAndOldSettingDropped() {
		assertEquals(500.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": 5000}"));
		assertEquals(0.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": -2}"));
		assertEquals(7.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": 7}"));
		// A current file ignores a stray old setting.
		assertEquals(500.0F, cap("{\"configVersion\": 5, \"kamikazeExplosionPower\": 4.0}"));

		ServerConfig cfg = ServerConfig.parse("{\"kamikazeExplosionPower\": 4.0}");
		assertNull(cfg.kamikazeExplosionPower);
		String written = new Gson().toJson(cfg);
		assertFalse(written.contains("\"kamikazeExplosionPower\""), written);
	}

	@Test
	void droneLightLevelDefaultsToFullAndIsClamped() {
		// Files from before 0.3.7 have no droneLightLevel: drone lights are on at full brightness.
		assertEquals(15, ServerConfig.parse("{\"configVersion\": 5}").droneLightLevel);
		assertEquals(0, ServerConfig.parse("{\"droneLightLevel\": 0}").droneLightLevel);
		assertEquals(8, ServerConfig.parse("{\"droneLightLevel\": 8}").droneLightLevel);
		assertEquals(15, ServerConfig.parse("{\"droneLightLevel\": 99}").droneLightLevel);
		assertEquals(0, ServerConfig.parse("{\"droneLightLevel\": -3}").droneLightLevel);
	}

	@Test
	void zeroFourRulesDefaultOnForOldFiles() {
		// Files from before 0.4.0 have none of the new rules: wear, rescue and watching are on, jammers at defaults.
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 5}");
		assertTrue(cfg.persistentWear);
		assertTrue(cfg.allowGpsRescue);
		assertTrue(cfg.allowSpectating);
		assertEquals(48, cfg.jammerRadius);
		assertEquals(64, cfg.handheldJammerRange);
		assertEquals(20F, cfg.handheldJammerAngle);
		assertEquals(6, cfg.configVersion);
	}

	@Test
	void jammerRulesAreClamped() {
		ServerConfig cfg = ServerConfig.parse("{\"jammerRadius\": 9999, \"handheldJammerRange\": -5, \"handheldJammerAngle\": 400,"
			+ " \"maxRangeBlocks\": -1}");
		assertEquals(ServerConfig.MAX_JAMMER_RANGE, cfg.jammerRadius);
		assertEquals(0, cfg.handheldJammerRange);
		assertEquals(90F, cfg.handheldJammerAngle);
		assertEquals(0, cfg.maxRangeBlocks);
		assertEquals(1F, ServerConfig.parse("{\"handheldJammerAngle\": 0}").handheldJammerAngle);
	}

	@Test
	void rulesRoundTripThroughJson() {
		// The Server Rules screen sends toJson() back; reading it must give the same rules.
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 6, \"persistentWear\": false, \"jammerRadius\": 12,"
			+ " \"quickDeploy\": \"ALWAYS\", \"kamikazeMaxExplosionPower\": 7}");
		ServerConfig back = ServerConfig.parse(cfg.toJson());
		assertEquals(cfg.toJson(), back.toJson());
		assertFalse(back.persistentWear);
		assertEquals(12, back.jammerRadius);
		assertEquals(ServerConfig.QuickDeploy.ALWAYS, back.quickDeploy);
		assertEquals(7F, back.kamikazeMaxExplosionPower);
	}

	@Test
	void mobsShootDronesUnlessTurnedOff() {
		// Files from before 0.5.0 don't have the rule: on.
		assertTrue(ServerConfig.parse("{\"configVersion\": 6}").mobsShootDrones);
		assertFalse(ServerConfig.parse("{\"configVersion\": 6, \"mobsShootDrones\": false}").mobsShootDrones);
	}

	@Test
	void mobAccuracyDefaultsToVanillaAndIsClamped() {
		// Files written before the rule existed: 100 %.
		assertEquals(100, ServerConfig.parse("{\"configVersion\": 6}").mobAccuracyPercent);
		assertEquals(35, ServerConfig.parse("{\"mobAccuracyPercent\": 35}").mobAccuracyPercent);
		assertEquals(0, ServerConfig.parse("{\"mobAccuracyPercent\": -10}").mobAccuracyPercent);
		assertEquals(200, ServerConfig.parse("{\"mobAccuracyPercent\": 999}").mobAccuracyPercent);
	}
}
