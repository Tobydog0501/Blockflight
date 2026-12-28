package net.blockflight.item;

import net.blockflight.registry.ModItems;
import net.minecraft.world.entity.player.Player;

/**
 * Direction Finder: while it's held it beeps faster and higher the better it points at the radio of somebody who's flying a drone ({@link
 * net.blockflight.server.DirectionFinder}).
 */
public class DirectionFinderItem extends HintItem {
	public DirectionFinderItem(Properties properties) {
		super(properties, "tooltip.blockflight.direction_finder");
	}

	/** Whether the player has one in a hand. */
	public static boolean held(Player player) {
		return player.getMainHandItem().is(ModItems.DIRECTION_FINDER) || player.getOffhandItem().is(ModItems.DIRECTION_FINDER);
	}
}
