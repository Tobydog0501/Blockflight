package net.blockflight.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The GUI calls that 26.1 renamed (drawString became text, setScreen moved to gui, ...), so the rest of the code needs no
 * version blocks for them. Each helper calls the overload it is named after, on either version.
 */
public final class Gfx {
	private Gfx() {
	}

	/** The screen that's open, or null. */
	public static @Nullable Screen screen() {
		//? if >=26.1 {
		return Minecraft.getInstance().gui.screen();
		//?} else {
		/*return Minecraft.getInstance().screen;
		*///?}
	}

	/** Opens a screen (null closes the current one). */
	public static void setScreen(@Nullable Screen screen) {
		//? if >=26.1 {
		Minecraft.getInstance().gui.setScreen(screen);
		//?} else {
		/*Minecraft.getInstance().setScreen(screen);
		*///?}
	}

	//? if >=26.1 {
	public static void text(GuiGraphicsExtractor g, Font font, @Nullable String text, int x, int y, int color) {
		g.text(font, text, x, y, color);
	}

	public static void text(GuiGraphicsExtractor g, Font font, @Nullable String text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, color, shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.text(font, text, x, y, color);
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, color, shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color) {
		g.text(font, text, x, y, color);
	}

	public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, color, shadow);
	}

	public static void centered(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		g.centeredText(font, text, x, y, color);
	}

	public static void centered(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.centeredText(font, text, x, y, color);
	}

	public static void centered(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color) {
		g.centeredText(font, text, x, y, color);
	}

	public static void outline(GuiGraphicsExtractor g, int x, int y, int width, int height, int color) {
		g.outline(x, y, width, height, color);
	}

	public static void wrap(GuiGraphicsExtractor g, Font font, FormattedText text, int x, int y, int width, int color) {
		g.textWithWordWrap(font, text, x, y, width, color);
	}
	//?} else {
	/*public static void text(GuiGraphics g, Font font, @Nullable String text, int x, int y, int color) {
		g.drawString(font, text, x, y, color);
	}

	public static void text(GuiGraphics g, Font font, @Nullable String text, int x, int y, int color, boolean shadow) {
		g.drawString(font, text, x, y, color, shadow);
	}

	public static void text(GuiGraphics g, Font font, Component text, int x, int y, int color) {
		g.drawString(font, text, x, y, color);
	}

	public static void text(GuiGraphics g, Font font, Component text, int x, int y, int color, boolean shadow) {
		g.drawString(font, text, x, y, color, shadow);
	}

	public static void text(GuiGraphics g, Font font, FormattedCharSequence text, int x, int y, int color) {
		g.drawString(font, text, x, y, color);
	}

	public static void text(GuiGraphics g, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		g.drawString(font, text, x, y, color, shadow);
	}

	public static void centered(GuiGraphics g, Font font, String text, int x, int y, int color) {
		g.drawCenteredString(font, text, x, y, color);
	}

	public static void centered(GuiGraphics g, Font font, Component text, int x, int y, int color) {
		g.drawCenteredString(font, text, x, y, color);
	}

	public static void centered(GuiGraphics g, Font font, FormattedCharSequence text, int x, int y, int color) {
		g.drawCenteredString(font, text, x, y, color);
	}

	public static void outline(GuiGraphics g, int x, int y, int width, int height, int color) {
		g.renderOutline(x, y, width, height, color);
	}

	public static void wrap(GuiGraphics g, Font font, FormattedText text, int x, int y, int width, int color) {
		g.drawWordWrap(font, text, x, y, width, color);
	}
	*///?}
}
