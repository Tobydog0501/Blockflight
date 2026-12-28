package net.blockflight.client.radar;

import net.blockflight.client.render.Gfx;
import net.blockflight.physics.DirectionFinding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.network.chat.Component;

/** The Direction Finder's meter, under the crosshair while it's held: how loud the radio is that it hears, with a mark at the loudest of the last two seconds. */
final class FinderHud {
	private static final int SEGMENTS = 24;
	/** Of one segment, with the gap after it. */
	private static final int STEP = 4;
	private static final int WIDTH = SEGMENTS * STEP - 1;
	private static final int HEIGHT = 5;
	/** How far under the middle of the screen it is. */
	private static final int DOWN = 18;
	private static final int BACK = 0x90101410;
	private static final int UNLIT = 0x38FFFFFF;
	private static final int WEAK = 0xFF58E07C;
	private static final int STRONG = 0xFFFFC84A;
	private static final int CLOSE = 0xFFFF6A4D;

	private FinderHud() {
	}

	//? if >=26.1 {
	static void draw(GuiGraphicsExtractor g, float partialTick) {
	//?} else {
	/*static void draw(GuiGraphics g, float partialTick) {
	*///?}
		if (!FinderReading.held()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int left = (g.guiWidth() - WIDTH) / 2;
		int top = g.guiHeight() / 2 + DOWN;
		double share = Math.min(1, FinderReading.db(partialTick) / DirectionFinding.FULL);
		g.fill(left - 3, top - 3, left + WIDTH + 3, top + HEIGHT + 13, BACK);
		int lit = (int) Math.round(share * SEGMENTS);
		for (int i = 0; i < SEGMENTS; i++) {
			int x = left + i * STEP;
			g.fill(x, top, x + STEP - 1, top + HEIGHT, i < lit ? color(i) : UNLIT);
		}
		int mark = (int) Math.round(Math.min(1, FinderReading.mark() / DirectionFinding.FULL) * SEGMENTS);
		if (mark > 0) {
			int x = left + mark * STEP - 1;
			g.fill(x - 1, top - 2, x, top + HEIGHT + 2, 0xFFFFFFFF);
		}
		Component text = FinderReading.off() ? Component.translatable("gui.blockflight.finder.off")
			: FinderReading.hears() ? Component.translatable("gui.blockflight.finder.db", Math.round(FinderReading.db(partialTick)))
			: Component.translatable("gui.blockflight.finder.nothing");
		Gfx.text(g, font, text, (g.guiWidth() - font.width(text)) / 2, top + HEIGHT + 3, FinderReading.hears() ? 0xFFFFFFFF : 0xFFA0A0A0, false);
	}

	private static int color(int segment) {
		return segment < SEGMENTS * 0.58 ? WEAK : segment < SEGMENTS * 0.83 ? STRONG : CLOSE;
	}
}
