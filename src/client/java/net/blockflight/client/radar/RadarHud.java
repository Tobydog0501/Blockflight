package net.blockflight.client.radar;

//? if fabric && >=1.21.11 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
//?}
import net.blockflight.client.render.Gfx;
import net.blockflight.client.session.FpvSession;
import net.blockflight.item.RadarMapItem;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
//?}
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/** The Portable Radar Map's scope, at the bottom right of the screen while the player holds one, the {@link FinderHud meter} of a Direction Finder, and the {@link PointHud bar} while they point. */
//? if fabric && >=1.21.11 {
public final class RadarHud implements HudElement {
//?} else {
/*public final class RadarHud {
*///?}
	private static final int MARGIN = 4;
	/** Half the hotbar with the offhand slot, and the bars above it: what the panel must stay clear of. */
	private static final int HOTBAR_HALF_WIDTH = 124;
	private static final int HOTBAR_HEIGHT = 52;

	//? if fabric && >=26.1 {
	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		draw(g, deltaTracker.getGameTimeDeltaPartialTick(false));
	}
	//?} elif >=26.1 {
	/*public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		draw(g, deltaTracker.getGameTimeDeltaPartialTick(false));
	}
	*///?} elif fabric && >=1.21.11 {
	/*@Override
	public void render(GuiGraphics g, DeltaTracker deltaTracker) {
		draw(g, deltaTracker.getGameTimeDeltaPartialTick(false));
	}
	*///?} elif >=1.21 {
	/*public void render(GuiGraphics g, DeltaTracker deltaTracker) {
		draw(g, deltaTracker.getGameTimeDeltaPartialTick(false));
	}
	*///?} else {
	/*public void render(GuiGraphics g, float partialTick) {
		draw(g, partialTick);
	}
	*///?}

	//? if >=26.1 {
	private static void draw(GuiGraphicsExtractor g, float partialTick) {
	//?} else {
	/*private static void draw(GuiGraphics g, float partialTick) {
	*///?}
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || FpvSession.lookingThroughGoggles()) {
			return; // the goggles cover the pilot's eyes
		}
		FinderHud.draw(g, partialTick);
		PointHud.draw(g, player, partialTick);
		ItemStack map = RadarMapItem.held(player);
		if (map.isEmpty()) {
			return;
		}
		GlobalPos link = ItemData.get(map, ModComponents.LINKED_RADAR);
		RadarS2C picture = RadarPictures.handheld(link != null ? link.pos() : null);
		RadarScope.Reader reader = null;
		if (picture != null) {
			BlockPos radar = picture.radar();
			reader = new RadarScope.Reader(player.getX() - radar.getX() - 0.5, player.getZ() - radar.getZ() - 0.5, player.getYRot());
		}
		int left = g.guiWidth() - RadarScope.SIZE - MARGIN;
		boolean overHotbar = left < g.guiWidth() / 2 + HOTBAR_HALF_WIDTH;
		int top = g.guiHeight() - RadarScope.SIZE - (overHotbar ? HOTBAR_HEIGHT : MARGIN);
		Gfx.push(g);
		Gfx.translate(g, left, top);
		RadarScope.draw((x, y, degrees, ox, oy, w, h, u, v) -> {
			Gfx.push(g);
			Gfx.translate(g, x, y);
			if (degrees != 0) {
				Gfx.rotate(g, (float) Math.toRadians(degrees));
			}
			Gfx.translate(g, ox, oy);
			Gfx.blit(g, RadarScope.TEXTURE, 0, 0, u, v, w, h, RadarScope.TEXTURE_SIZE, RadarScope.TEXTURE_SIZE);
			Gfx.pop(g);
		}, picture, mc.level.getGameTime() + (double) partialTick, reader);
		Gfx.pop(g);
	}
}
