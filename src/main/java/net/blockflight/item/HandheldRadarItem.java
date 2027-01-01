package net.blockflight.item;

import net.blockflight.registry.ModItems;
import net.minecraft.world.entity.player.Player;

/** Handheld Radar: while somebody holds it, in either hand, it shows the drones above them and the enemies that a scout has marked ({@link net.blockflight.server.HandheldRadars}). */
public class HandheldRadarItem extends HintItem {
	public HandheldRadarItem(Properties properties) {
		super(properties, "tooltip.blockflight.handheld_radar");
	}

	public static boolean held(Player player) {
		return player.getMainHandItem().is(ModItems.HANDHELD_RADAR) || player.getOffhandItem().is(ModItems.HANDHELD_RADAR);
	}
}
