package net.blockflight.client.radar;

import net.blockflight.client.render.Gfx;
import net.blockflight.item.RadioItem;
import net.blockflight.registry.ModItems;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;

/** While the player points at a place with their radio, for their drone pilot: a bar under the crosshair that fills up, and how far away the place is. */
final class PointHud {
	private static final int WIDTH = 60;
	private static final int DOWN = 18;
	/** How far a player can point (VillagerPilots.POINT). */
	private static final double FAR = 128;

	private PointHud() {
	}

	//? if >=26.1 {
	static void draw(GuiGraphicsExtractor g, LocalPlayer player, float partialTick) {
	//?} else {
	/*static void draw(GuiGraphics g, LocalPlayer player, float partialTick) {
	*///?}
		if (!player.isUsingItem() || !player.getUseItem().is(ModItems.RADIO)) {
			return;
		}
		int left = (g.guiWidth() - WIDTH) / 2;
		int top = g.guiHeight() / 2 + DOWN;
		double part = Math.min(1, (player.getTicksUsingItem() + partialTick) / RadioItem.POINTING);
		HitResult hit = player.pick(FAR, partialTick, false);
		Component text = hit.getType() == HitResult.Type.MISS ? Component.translatable("gui.blockflight.pilot.nothing")
			: Component.translatable("gui.blockflight.pilot.point", Math.round(Math.sqrt(hit.distanceTo(player))), RadioItem.pilotsDrones);
		g.fill(left - 2, top - 2, left + WIDTH + 2, top + 4, 0x90101410);
		g.fill(left, top, left + (int) Math.round(WIDTH * part), top + 2, 0xFFFFC84A);
		var font = Minecraft.getInstance().font;
		Gfx.text(g, font, text, (g.guiWidth() - font.width(text)) / 2, top + 7, 0xFFFFFFFF, true);
	}
}
