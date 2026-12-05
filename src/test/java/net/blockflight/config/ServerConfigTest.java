package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ServerConfigTest {
	@Test
	void oldDefaultBlastFollowsTheNewDefault() {
		// Written by 0.3.0/0.3.1: every field, no configVersion.
		ServerConfig cfg = ServerConfig.parse("{\"quickDeploy\": \"ALWAYS\", \"kamikazeExplosionPower\": 3.0, \"kamikazeBreaksBlocks\": false}");
		assertEquals(ServerConfig.DEFAULT_EXPLOSION_POWER, cfg.kamikazeExplosionPower);
		assertEquals(ServerConfig.QuickDeploy.ALWAYS, cfg.quickDeploy);
		assertEquals(false, cfg.kamikazeBreaksBlocks);
		assertEquals(2, cfg.configVersion);
	}

	@Test
	void chosenBlastIsKept() {
		assertEquals(4.0F, ServerConfig.parse("{\"kamikazeExplosionPower\": 4.0}").kamikazeExplosionPower);
		// Once the file is current, 3 is a deliberate choice.
		assertEquals(3.0F, ServerConfig.parse("{\"configVersion\": 2, \"kamikazeExplosionPower\": 3.0}").kamikazeExplosionPower);
		assertEquals(10.0F, ServerConfig.parse("{\"configVersion\": 2, \"kamikazeExplosionPower\": 50}").kamikazeExplosionPower);
		assertEquals(ServerConfig.DEFAULT_EXPLOSION_POWER, ServerConfig.parse("{}").kamikazeExplosionPower);
	}
}
