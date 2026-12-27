package net.blockflight.client.compat;

import net.blockflight.client.session.FpvSession;
import net.blockflight.compat.TaczCompat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * TaCZ (guns) has the same default keys as this mod for H, G, Z, V and R, and on NeoForge and Forge every mod that has a key reacts to it. So with a gun in
 * the hand a key that both have is TaCZ's, and in the goggles all of them are ours ({@code TaczKeysMixin}).
 */
public final class TaczKeys {
	private TaczKeys() {
	}

	/** Whether TaCZ gets this press of one of our keys. */
	public static boolean takes(KeyMapping ours) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || FpvSession.lookingThroughGoggles() || !TaczCompat.isGun(mc.player.getMainHandItem())) {
			return false;
		}
		for (KeyMapping other : mc.options.keyMappings) {
			if (other.getName().startsWith("key.tacz.") && !other.isUnbound() && other.same(ours)) return true;
		}
		return false;
	}
}
