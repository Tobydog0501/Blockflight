package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.util.Map;
import net.blockflight.network.ModPayloads;
import net.blockflight.physics.Frame;
import net.blockflight.physics.FrameSpec;
import org.junit.jupiter.api.Test;

class ServerConfigTest {
	private static float cap(String json) {
		return ServerConfig.parse(json).kamikazeMaxExplosionPower;
	}

	@Test
	void capDefaultsToTheMostAndIsClamped() {
		assertEquals(500.0F, ServerConfig.MAX_EXPLOSION_POWER);
		assertEquals(500.0F, cap("{}"));
		assertEquals(500.0F, cap("{\"kamikazeMaxExplosionPower\": 5000}"));
		assertEquals(0.0F, cap("{\"kamikazeMaxExplosionPower\": -2}"));
		assertEquals(7.0F, cap("{\"configVersion\": 5, \"kamikazeMaxExplosionPower\": 7}"));
		assertEquals(ServerConfig.CURRENT_VERSION, ServerConfig.parse("{\"configVersion\": 5}").configVersion);
	}

	@Test
	void droneLightLevelDefaultsToFullAndIsClamped() {
		// Files from before 0.3.7 have no droneLightLevel: flashlights are on at full brightness.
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
	void radarRulesDefaultAndAreClamped() {
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 6}");
		assertEquals(160, cfg.radarRange);
		assertEquals(3, cfg.radarMinHeight);
		assertEquals(1F, cfg.radarDelaySeconds);
		cfg = ServerConfig.parse("{\"radarRange\": 9999, \"radarMinHeight\": 500, \"radarDelaySeconds\": 1000}");
		assertEquals(ServerConfig.MAX_RADAR_RANGE, cfg.radarRange);
		assertEquals(ServerConfig.MAX_RADAR_HEIGHT, cfg.radarMinHeight);
		assertEquals(ServerConfig.MAX_RADAR_DELAY, cfg.radarDelaySeconds);
		cfg = ServerConfig.parse("{\"radarRange\": -5, \"radarMinHeight\": -5, \"radarDelaySeconds\": -1}");
		assertEquals(0, cfg.radarRange);
		assertEquals(0, cfg.radarMinHeight);
		assertEquals(0F, cfg.radarDelaySeconds);
		assertEquals(2.5F, ServerConfig.parse("{\"radarDelaySeconds\": 2.5}").radarDelaySeconds);
	}

	@Test
	void crewsComeUnlessSomebodyTurnsThemOff() {
		ServerConfig cfg = ServerConfig.parse("{\"mobsShootDrones\": true}");
		assertEquals(25, cfg.enemyCrewPercent);
		assertTrue(cfg.enemyKamikazes);
		cfg = ServerConfig.parse("{\"enemyCrewPercent\": -5, \"enemyKamikazes\": false}");
		assertEquals(0, cfg.enemyCrewPercent);
		assertFalse(cfg.enemyKamikazes);
		assertEquals(100, ServerConfig.parse("{\"enemyCrewPercent\": 500}").enemyCrewPercent);
	}

	@Test
	void theFindersRangeDefaultsAndIsClamped() {
		assertEquals(200, ServerConfig.parse("{\"radarRange\": 100}").finderRange);
		assertEquals(80, ServerConfig.parse("{\"radarRange\": 100}").handheldRadarRange);
		assertEquals(64, ServerConfig.parse("{\"radarRange\": 100}").scoutRange);
		assertEquals(0, ServerConfig.parse("{\"handheldRadarRange\": -3}").handheldRadarRange);
		assertEquals(ServerConfig.MAX_RADAR_RANGE, ServerConfig.parse("{\"handheldRadarRange\": 99999}").handheldRadarRange);
		assertEquals(0, ServerConfig.parse("{\"scoutRange\": -3}").scoutRange);
		assertEquals(ServerConfig.MAX_SCOUT_RANGE, ServerConfig.parse("{\"scoutRange\": 99999}").scoutRange);
		assertEquals(0, ServerConfig.parse("{\"finderRange\": -3}").finderRange);
		assertEquals(ServerConfig.MAX_FINDER_RANGE, ServerConfig.parse("{\"finderRange\": 99999}").finderRange);
	}

	@Test
	void interceptorRulesDefaultAndAreClamped() {
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 6}");
		assertEquals(160, cfg.interceptorRange);
		assertEquals(2F, cfg.interceptorDelaySeconds);
		cfg = ServerConfig.parse("{\"interceptorRange\": 9999, \"interceptorDelaySeconds\": 1000}");
		assertEquals(ServerConfig.MAX_INTERCEPTOR_RANGE, cfg.interceptorRange);
		assertEquals(ServerConfig.MAX_INTERCEPTOR_DELAY, cfg.interceptorDelaySeconds);
		cfg = ServerConfig.parse("{\"interceptorRange\": -5, \"interceptorDelaySeconds\": -1}");
		assertEquals(0, cfg.interceptorRange);
		assertEquals(0F, cfg.interceptorDelaySeconds);
		assertEquals(3.5F, ServerConfig.parse("{\"interceptorDelaySeconds\": 3.5}").interceptorDelaySeconds);
		assertEquals(180, ServerConfig.parse("{\"interceptorRange\": 100}").interceptorSpeedKmh);
		assertEquals(ServerConfig.MIN_INTERCEPTOR_SPEED, ServerConfig.parse("{\"interceptorSpeedKmh\": 0}").interceptorSpeedKmh);
		assertEquals(ServerConfig.MAX_INTERCEPTOR_SPEED, ServerConfig.parse("{\"interceptorSpeedKmh\": 99999}").interceptorSpeedKmh);
		assertEquals(300, ServerConfig.parse("{\"interceptorSpeedKmh\": 300}").interceptorSpeedKmh);
	}

	/** As the README says: at 180 km/h it's a second for every 50 blocks. */
	@Test
	void aShotTakesLongerTheFartherAwayTheDroneIs() {
		ServerConfig cfg = ServerConfig.parse("{}");
		assertEquals(0, cfg.interceptorTicks(0));
		assertEquals(10, cfg.interceptorTicks(25));
		assertEquals(20, cfg.interceptorTicks(50));
		assertEquals(32, cfg.interceptorTicks(80));
		assertEquals(40, cfg.interceptorTicks(100));
		assertEquals(64, cfg.interceptorTicks(160));
		cfg.interceptorSpeedKmh = 360;
		assertEquals(32, cfg.interceptorTicks(160));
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

	@Test
	void framesDefaultToTheBuiltInHardware() {
		// Files from before 0.6.1 have no frames.
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 6}");
		for (Frame f : Frame.values()) {
			assertEquals(new Gson().toJson(FrameSpec.defaults(f)), new Gson().toJson(cfg.frames.get(f.id)), f.label);
		}
		assertEquals(4, cfg.frames.size());
	}

	@Test
	void aFrameLeftPartlyOutKeepsItsOwnDefaults() {
		// Only the 3" weight given: its thrust and pack stay the 3"'s (not FrameSpec's or the 5"'s).
		ServerConfig cfg = ServerConfig.parse("{\"frames\": {\"3in\": {\"massGrams\": 300, \"invincible\": true}, \"12in\": {}}}");
		FrameSpec three = cfg.frames.get("3in");
		assertEquals(300, three.massGrams, 1e-9);
		assertTrue(three.invincible);
		assertEquals(550, three.motorThrustGrams, 1e-9);
		assertEquals(4, three.batteryCells);
		assertEquals(0, three.maxPayloadGrams, 1e-9);
		assertEquals(2000, cfg.frames.get("10in").massGrams, 1e-9);
		assertNull(cfg.frames.get("12in"), "unknown frames are dropped");
	}

	@Test
	void frameValuesAreClamped() {
		ServerConfig cfg = ServerConfig.parse("{\"frames\": {\"5in\": {\"massGrams\": -5, \"batteryCells\": 40,"
			+ " \"hitboxSize\": 9, \"maxPayloadGrams\": 1e9, \"crashThreshold\": \"fast\"}, \"7in\": \"nonsense\"}}");
		FrameSpec five = cfg.frames.get("5in");
		// "fast" isn't a number: the whole 5" falls back to its defaults rather than half-applying.
		assertEquals(650, five.massGrams, 1e-9);
		cfg = ServerConfig.parse("{\"frames\": {\"5in\": {\"massGrams\": -5, \"batteryCells\": 40, \"hitboxSize\": 9,"
			+ " \"maxPayloadGrams\": 1e9}}}");
		five = cfg.frames.get("5in");
		assertEquals(20, five.massGrams, 1e-9);
		assertEquals(8, five.batteryCells);
		assertEquals(1.0, five.hitboxSize, 1e-9);
		assertEquals(FrameSpec.MAX_PAYLOAD_GRAMS, five.maxPayloadGrams, 1e-9);
		assertEquals(1500, cfg.frames.get("7in").maxPayloadGrams, 1e-9);
	}

	@Test
	void savedRulesWithoutFramesKeepTheCurrentOnes() {
		// A client older than 0.6.1 saving the Server Rules screen sends no frames.
		Map<String, FrameSpec> mine = ServerConfig.parse("{\"frames\": {\"10in\": {\"maxPayloadGrams\": 4000}}}").frames;
		ServerConfig cfg = ServerConfig.parse("{\"jammerRadius\": 5}", mine);
		assertEquals(4000, cfg.frames.get("10in").maxPayloadGrams, 1e-9);
		assertEquals(2400, ServerConfig.parse("{\"jammerRadius\": 5}").frames.get("10in").maxPayloadGrams, 1e-9);
	}

	@Test
	void rulesWithFramesStillFitInOnePacket() {
		ServerConfig cfg = ServerConfig.parse("{}");
		String json = cfg.toJson();
		assertTrue(json.length() < ModPayloads.MAX_RULES_JSON / 2, "rules JSON is " + json.length() + " chars");
		assertEquals(json, ServerConfig.parse(json).toJson());
	}

	@Test
	void freecamCheck() {
		assertEquals(ServerConfig.FreecamRule.WARN, ServerConfig.parse("{}").freecamCheck);
		assertEquals(ServerConfig.FreecamRule.WARN, ServerConfig.parse("{\"allowFreecam\": false}").freecamCheck);
		for (ServerConfig.FreecamRule rule : ServerConfig.FreecamRule.values()) {
			assertEquals(rule, ServerConfig.parse("{\"freecamCheck\": \"" + rule + "\"}").freecamCheck);
		}
		// A typo or nothing at all: the default.
		assertEquals(ServerConfig.FreecamRule.WARN, ServerConfig.parse("{\"freecamCheck\": \"kick them\"}").freecamCheck);
		assertEquals(ServerConfig.FreecamRule.WARN, ServerConfig.parse("{\"freecamCheck\": null}").freecamCheck);
	}

	@Test
	void fairPlayIsOnUnlessSomebodyTurnsItOff() {
		ServerConfig cfg = ServerConfig.parse("{\"configVersion\": 6}");
		assertTrue(cfg.fairPlay);
		assertEquals(100, cfg.windPercent);
		assertFalse(ServerConfig.parse("{\"fairPlay\": false}").fairPlay);
		assertEquals(ServerConfig.MAX_WIND_PERCENT, ServerConfig.parse("{\"windPercent\": 900}").windPercent);
		assertEquals(0, ServerConfig.parse("{\"windPercent\": -5}").windPercent);
		assertEquals(400, cfg.fiberLength);
		assertEquals(ServerConfig.MIN_FIBER, ServerConfig.parse("{\"fiberLength\": 0}").fiberLength);
		assertEquals(ServerConfig.MAX_FIBER, ServerConfig.parse("{\"fiberLength\": 99999}").fiberLength);
		assertEquals(10, cfg.fiberStaysMinutes);
		assertEquals(0, ServerConfig.parse("{\"fiberStaysMinutes\": -1}").fiberStaysMinutes);
		assertEquals(ServerConfig.MAX_FIBER_MINUTES, ServerConfig.parse("{\"fiberStaysMinutes\": 99999}").fiberStaysMinutes);
	}

	/** An operator with an older version changes a rule on the screen: it sends all the rules it knows. */
	@Test
	void rulesThatAnOlderClientDoesntKnowStay() {
		ServerConfig now = new ServerConfig();
		now.fairPlay = false;
		now.windPercent = 40;
		now.freecamCheck = ServerConfig.FreecamRule.KICK;
		now.finderRange = 64;
		now.fiberStaysMinutes = 3;
		now.enemyCrewPercent = 0;
		now.enemyKamikazes = false;
		String sent = "{\"maxRangeBlocks\": 300}";
		ServerConfig cfg = ServerConfig.parse(sent);
		ServerConfig.keepUnknownRules(cfg, com.google.gson.JsonParser.parseString(sent).getAsJsonObject(), now);
		assertEquals(300, cfg.maxRangeBlocks);
		assertFalse(cfg.fairPlay);
		assertEquals(40, cfg.windPercent);
		assertEquals(now.freecamCheck, cfg.freecamCheck);
		assertEquals(64, cfg.finderRange);
		assertEquals(3, cfg.fiberStaysMinutes);
		assertEquals(0, cfg.enemyCrewPercent);
		assertFalse(cfg.enemyKamikazes);
		sent = "{\"fairPlay\": true, \"windPercent\": 70, \"freecamCheck\": \"OFF\"}";
		cfg = ServerConfig.parse(sent);
		ServerConfig.keepUnknownRules(cfg, com.google.gson.JsonParser.parseString(sent).getAsJsonObject(), now);
		assertTrue(cfg.fairPlay && cfg.windPercent == 70 && cfg.freecamCheck == ServerConfig.FreecamRule.OFF);
	}
}
