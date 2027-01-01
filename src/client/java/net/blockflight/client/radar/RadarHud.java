package net.blockflight.client.radar;

import java.util.ArrayList;
import java.util.List;
//? if fabric && >=1.21.11 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
//?}
import net.blockflight.client.render.Gfx;
import net.blockflight.client.session.FpvSession;
import net.blockflight.item.HandheldRadarItem;
import net.blockflight.item.RadarMapItem;
import net.blockflight.network.ModPayloads.HandheldRadarS2C;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.radar.RadarTracks;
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
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The scope of a Portable Radar Map or a Handheld Radar, at the bottom right of the screen while the player holds one (with both, one above the other), the {@link FinderHud meter} of a Direction Finder, and the {@link PointHud bar} while they point. */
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
		boolean handheld = HandheldRadarItem.held(player);
		int scopes = (handheld ? 1 : 0) + (map.isEmpty() ? 0 : 1);
		if (handheld) {
			scope(g, 0, scopes, around(player, partialTick), moved(RadarPictures.around(), player, partialTick), new RadarScope.Reader(0, 0, player.getYRot()), partialTick);
		}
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
		scope(g, scopes - 1, scopes, picture, RadarPictures.handheldSpots(), reader, partialTick);
	}

	/** The Handheld Radar's picture as a radar's that stands where the player is now: they've moved on since it was made. */
	private static @Nullable RadarS2C around(LocalPlayer player, float partialTick) {
		HandheldRadarS2C p = RadarPictures.around();
		if (p == null) {
			return null;
		}
		if (p.range() <= 0) {
			return RadarS2C.blank(BlockPos.ZERO, true, RadarS2C.NO_SIGNAL, BlockPos.ZERO);
		}
		Vec3 me = player.getPosition(partialTick);
		List<RadarTracks.Contact> contacts = new ArrayList<>(p.contacts().size());
		for (RadarTracks.Contact c : p.contacts()) {
			contacts.add(new RadarTracks.Contact((float) (c.dx() + p.x() - me.x), (float) (c.dz() + p.z() - me.z), c.height(), c.friend()));
		}
		return new RadarS2C(BlockPos.ZERO, true, RadarS2C.OK, BlockPos.ZERO, p.range(), contacts);
	}

	private static List<Spot> moved(@Nullable HandheldRadarS2C p, LocalPlayer player, float partialTick) {
		if (p == null || p.spots().isEmpty()) {
			return List.of();
		}
		Vec3 me = player.getPosition(partialTick);
		List<Spot> spots = new ArrayList<>(p.spots().size());
		for (Spot s : p.spots()) spots.add(new Spot((float) (s.dx() + p.x() - me.x), (float) (s.dz() + p.z() - me.z), s.ago()));
		return spots;
	}

	/** One scope of {@code of}; the next {@code number} goes above it. In a small window two are drawn smaller, so that both are on the screen. */
	//? if >=26.1 {
	private static void scope(GuiGraphicsExtractor g, int number, int of, @Nullable RadarS2C picture, List<Spot> spots, RadarScope.@Nullable Reader reader, float partialTick) {
	//?} else {
	/*private static void scope(GuiGraphics g, int number, int of, @Nullable RadarS2C picture, List<Spot> spots, RadarScope.@Nullable Reader reader, float partialTick) {
	*///?}
		int left = g.guiWidth() - RadarScope.SIZE - MARGIN;
		boolean overHotbar = left < g.guiWidth() / 2 + HOTBAR_HALF_WIDTH;
		int bottom = g.guiHeight() - (overHotbar ? HOTBAR_HEIGHT : MARGIN);
		float scale = Math.min(1, (bottom - MARGIN * of) / (float) (RadarScope.SIZE * of));
		Gfx.push(g);
		Gfx.translate(g, left + RadarScope.SIZE * (1 - scale), bottom - RadarScope.SIZE * scale * (number + 1) - MARGIN * number);
		if (scale < 1) Gfx.scale(g, scale, scale);
		RadarScope.draw((x, y, degrees, ox, oy, w, h, u, v) -> {
			Gfx.push(g);
			Gfx.translate(g, x, y);
			if (degrees != 0) {
				Gfx.rotate(g, (float) Math.toRadians(degrees));
			}
			Gfx.translate(g, ox, oy);
			Gfx.blit(g, RadarScope.TEXTURE, 0, 0, u, v, w, h, RadarScope.TEXTURE_SIZE, RadarScope.TEXTURE_SIZE);
			Gfx.pop(g);
		}, picture, spots, Minecraft.getInstance().level.getGameTime() + (double) partialTick, reader);
		Gfx.pop(g);
	}
}
