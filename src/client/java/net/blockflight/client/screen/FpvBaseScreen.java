package net.blockflight.client.screen;

import net.blockflight.client.input.JoystickManager;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Common bits for the mod's screens: parent navigation, live radio polling and drawing helpers. */
public abstract class FpvBaseScreen extends Screen {
	protected final @Nullable Screen parent;

	protected FpvBaseScreen(Component title, @Nullable Screen parent) {
		super(title);
		this.parent = parent;
	}

	@Override
	public void onClose() {
		//? if >=26.1 {
		minecraft.gui.setScreen(parent);
		//?} else {
		/*minecraft.setScreen(parent);
		*///?}
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
	*///?}
		// The game loop may not poll while a screen is open (e.g. on the title screen).
		JoystickManager.get().poll();
		//? if >=26.1 {
		super.extractRenderState(g, mouseX, mouseY, a);
		//?} else {
		/*super.render(g, mouseX, mouseY, a);
		*///?}
		if (showTitle()) {
			//? if >=26.1 {
			g.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
			//?} else {
			/*g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
			*///?}
		}
	}

	protected boolean showTitle() {
		return true;
	}

	/** Horizontal bar for a value in -1..1. */
	//? if >=26.1 {
	protected void bipolarBar(GuiGraphicsExtractor g, int x, int y, int w, int h, double v, int color) {
	//?} else {
	/*protected void bipolarBar(GuiGraphics g, int x, int y, int w, int h, double v, int color) {
	*///?}
		g.fill(x, y, x + w, y + h, 0xFF202020);
		//? if >=26.1 {
		g.outline(x, y, w, h, 0xFF606060);
		//?} else {
		/*g.renderOutline(x, y, w, h, 0xFF606060);
		*///?}
		int mid = x + w / 2;
		int end = mid + (int) Math.round(Math.max(-1, Math.min(1, v)) * (w / 2 - 1));
		g.fill(Math.min(mid, end), y + 1, Math.max(mid, end) + 1, y + h - 1, color);
		g.fill(mid, y, mid + 1, y + h, 0xFF909090);
	}

	/** Horizontal bar for a value in 0..1. */
	//? if >=26.1 {
	protected void unipolarBar(GuiGraphicsExtractor g, int x, int y, int w, int h, double v, int color) {
	//?} else {
	/*protected void unipolarBar(GuiGraphics g, int x, int y, int w, int h, double v, int color) {
	*///?}
		g.fill(x, y, x + w, y + h, 0xFF202020);
		//? if >=26.1 {
		g.outline(x, y, w, h, 0xFF606060);
		//?} else {
		/*g.renderOutline(x, y, w, h, 0xFF606060);
		*///?}
		int end = x + 1 + (int) Math.round(Math.max(0, Math.min(1, v)) * (w - 2));
		g.fill(x + 1, y + 1, end, y + h - 1, color);
	}

	protected static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}
}
