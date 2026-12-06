package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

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
		assertEquals(10.0F, cap("{\"configVersion\": 2, \"kamikazeExplosionPower\": 50}"));
	}

	@Test
	void capIsClampedAndOldSettingDropped() {
		assertEquals(10.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 50}"));
		assertEquals(0.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": -2}"));
		assertEquals(7.0F, cap("{\"configVersion\": 3, \"kamikazeMaxExplosionPower\": 7}"));
		// A current file ignores a stray old setting.
		assertEquals(10.0F, cap("{\"configVersion\": 3, \"kamikazeExplosionPower\": 4.0}"));

		ServerConfig cfg = ServerConfig.parse("{\"kamikazeExplosionPower\": 4.0}");
		assertNull(cfg.kamikazeExplosionPower);
		String written = new Gson().toJson(cfg);
		assertFalse(written.contains("\"kamikazeExplosionPower\""), written);
	}
}
