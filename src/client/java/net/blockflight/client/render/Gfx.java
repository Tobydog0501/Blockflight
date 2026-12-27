package net.blockflight.client.render;

//? if <1.21.11 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
*///?}
import java.net.URI;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The GUI calls that 26.1 renamed (drawString became text, setScreen moved to gui, ...), and the 2D transforms that were
 * a 3D PoseStack on 1.21.1, so the rest of the code needs no version blocks for them. Each helper calls the overload it
 * is named after, on every version.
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

	/** A cycle button builder showing {@code initial} first. */
	public static <T> CycleButton.Builder<T> cycleButton(Function<T, Component> name, T initial) {
		//? if >=1.21.11 {
		return CycleButton.builder(name, initial);
		//?} else {
		/*return CycleButton.<T>builder(name).withInitialValue(initial);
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

	/** Shows a line in the chat that only this player sees. */
	public static void chat(Component line) {
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		if (mc.gui != null && mc.gui.hud != null) mc.gui.hud.getChat().addClientSystemMessage(line);
		//?} else {
		/*if (mc.gui != null) mc.gui.getChat().addMessage(line);
		*///?}
	}

	/** Minecraft's own question whether to open a link in the browser or to copy it. After that it's back to {@code from}. */
	public static void openLink(Screen from, URI link) {
		//? if >=1.21 {
		ConfirmLinkScreen.confirmLinkNow(from, link);
		//?} else {
		/*ConfirmLinkScreen.confirmLinkNow(link.toString(), from, true);
		*///?}
	}

	//? if >=26.1 {
	public static void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
	}

	public static void pop(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	public static void translate(GuiGraphicsExtractor g, float x, float y) {
		g.pose().translate(x, y);
	}

	public static void scale(GuiGraphicsExtractor g, float x, float y) {
		g.pose().scale(x, y);
	}

	/** Turns clockwise on screen. */
	public static void rotate(GuiGraphicsExtractor g, float radians) {
		g.pose().rotate(radians);
	}
	//?} elif >=1.21.11 {
	/*public static void push(GuiGraphics g) {
		g.pose().pushMatrix();
	}

	public static void pop(GuiGraphics g) {
		g.pose().popMatrix();
	}

	public static void translate(GuiGraphics g, float x, float y) {
		g.pose().translate(x, y);
	}

	public static void scale(GuiGraphics g, float x, float y) {
		g.pose().scale(x, y);
	}

	public static void rotate(GuiGraphics g, float radians) {
		g.pose().rotate(radians);
	}
	*///?} else {
	/*public static void push(GuiGraphics g) {
		g.pose().pushPose();
	}

	public static void pop(GuiGraphics g) {
		g.pose().popPose();
	}

	public static void translate(GuiGraphics g, float x, float y) {
		g.pose().translate(x, y, 0);
	}

	public static void scale(GuiGraphics g, float x, float y) {
		g.pose().scale(x, y, 1);
	}

	public static void rotate(GuiGraphics g, float radians) {
		g.pose().mulPose(Axis.ZP.rotation(radians));
	}
	*///?}

	/** Draws the w x h piece at u, v of a texture that's textureWidth x textureHeight, one pixel to one. */
	//? if >=26.1 {
	public static void blit(GuiGraphicsExtractor g, Identifier texture, int x, int y, int u, int v, int w, int h, int textureWidth, int textureHeight) {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, textureWidth, textureHeight, -1);
	}
	//?} elif >=1.21.11 {
	/*public static void blit(GuiGraphics g, Identifier texture, int x, int y, int u, int v, int w, int h, int textureWidth, int textureHeight) {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, textureWidth, textureHeight, -1);
	}
	*///?} else {
	/*public static void blit(GuiGraphics g, Identifier texture, int x, int y, int u, int v, int w, int h, int textureWidth, int textureHeight) {
		RenderSystem.enableBlend();
		g.blit(texture, x, y, (float) u, (float) v, w, h, textureWidth, textureHeight);
		RenderSystem.disableBlend();
	}
	*///?}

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
