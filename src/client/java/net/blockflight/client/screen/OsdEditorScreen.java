package net.blockflight.client.screen;

import java.util.EnumMap;
import java.util.Map;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.render.OsdData;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.osd.Placement;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?} else {
/*import com.mojang.blaze3d.platform.InputConstants;
*///?}
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Betaflight-configurator-style OSD layout editor: drag elements around a preview of the video feed.
 * Left-drag moves (snaps to a 4 px grid, hold Shift for free placement), right-click hides/shows,
 * arrow keys nudge the selected element by one pixel.
 */
public class OsdEditorScreen extends FpvBaseScreen {
	private static final int GRID = 4;
	//? if >=26.1 {
	private static final int LEFT = 1;
	private static final int RIGHT = 3;
	//?} else {
	/*private static final int LEFT = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
	private static final int RIGHT = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
	*///?}

	private final OsdData sample = OsdData.sample();
	private final Map<OsdElement, OsdRenderer.Box> boxes = new EnumMap<>(OsdElement.class);
	private @Nullable OsdElement selected;
	private @Nullable OsdElement dragging;
	private double grabDx;
	private double grabDy;

	public OsdEditorScreen(@Nullable Screen parent) {
		super(Component.literal("OSD Layout"), parent);
	}

	@Override
	protected void init() {
		int cy = height / 2 + 34;
		addRenderableWidget(Button.builder(Component.literal("Reset layout"), b -> {
			OsdStore.get().resetLayout();
			selected = null;
		}).bounds(width / 2 - 123, cy, 80, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Style..."), b -> Gfx.setScreen(new OsdSettingsScreen(this)))
			.bounds(width / 2 - 40, cy, 80, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 + 43, cy, 80, 20).build());
	}

	@Override
	//? if >=26.1 {
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
	//?} else {
	/*public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float a) {
	*///?}
		// A stand-in for the video feed: sky, ground and a faint grid.
		g.fill(0, 0, width, height, 0xFF4A6278);
		g.fill(0, height / 2 + 10, width, height, 0xFF3F5A30);
		for (int x = 0; x < width; x += GRID * 4) {
			g.fill(x, 0, x + 1, height, 0x18FFFFFF);
		}
		for (int y = 0; y < height; y += GRID * 4) {
			g.fill(0, y, width, y + 1, 0x18FFFFFF);
		}
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
	*///?}
		OsdConfig cfg = OsdStore.get();
		OsdRenderer.drawCrosshair(g, cfg, width / 2, height / 2);
		OsdRenderer.drawHorizon(g, cfg, sample, width, height);
		boxes.clear();
		OsdElement hovered = null;
		for (OsdElement e : OsdElement.values()) {
			Placement p = cfg.placement(e);
			OsdRenderer.Box box = OsdRenderer.drawElement(g, cfg, sample, e, width, height, true, !p.enabled);
			boxes.put(e, box);
			if (box.contains(mouseX, mouseY)) hovered = e;
		}
		if (hovered != null && hovered != selected) {
			OsdRenderer.Box b = boxes.get(hovered);
			Gfx.outline(g, b.x0() - 1, b.y0() - 1, b.x1() - b.x0() + 2, b.y1() - b.y0() + 2, 0x80FFFFFF);
		}
		if (selected != null) {
			OsdRenderer.Box b = boxes.get(selected);
			Gfx.outline(g, b.x0() - 1, b.y0() - 1, b.x1() - b.x0() + 2, b.y1() - b.y0() + 2, 0xFFFFD060);
		}

		// The toolbar gets out of the way while an element is being dragged.
		for (var child : children()) {
			if (child instanceof Button b) b.visible = dragging == null;
		}
		//? if >=26.1 {
		super.extractRenderState(g, mouseX, mouseY, a);
		//?} else {
		/*super.render(g, mouseX, mouseY, a);
		*///?}
		if (dragging != null) {
			return;
		}
		String info = selected == null ? "Drag to move, right-click to hide/show, Shift = no snapping"
			: selected.displayName + (cfg.placement(selected).enabled ? "" : " (hidden)") + "  - arrows nudge, right-click hides";
		Gfx.centered(g, font, info, width / 2, height / 2 + 58, 0xFFFFFFFF);
		if (hovered != null && hovered != selected) {
			//? if >=1.21.11 {
			g.setTooltipForNextFrame(Component.literal(hovered.displayName), mouseX, mouseY);
			//?} else {
			/*setTooltipForNextRenderPass(Component.literal(hovered.displayName));
			*///?}
		}
	}

	private @Nullable OsdElement elementAt(double x, double y) {
		// Topmost = last drawn.
		OsdElement found = null;
		for (Map.Entry<OsdElement, OsdRenderer.Box> e : boxes.entrySet()) {
			if (e.getValue().contains(x, y)) found = e.getKey();
		}
		return found;
	}

	//? if >=1.21.11 {
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(event, doubleClick) || clicked(event.x(), event.y(), event.button());
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return dragged(event.x(), event.y(), event.hasShiftDown()) || super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return released() || super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int dx = event.isLeft() ? -1 : event.isRight() ? 1 : 0;
		int dy = event.isUp() ? -1 : event.isDown() ? 1 : 0;
		return nudge(dx, dy) || super.keyPressed(event);
	}
	//?} else {
	/*@Override
	public boolean mouseClicked(double x, double y, int button) {
		return super.mouseClicked(x, y, button) || clicked(x, y, button);
	}

	@Override
	public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return dragged(x, y, hasShiftDown()) || super.mouseDragged(x, y, button, dx, dy);
	}

	@Override
	public boolean mouseReleased(double x, double y, int button) {
		return released() || super.mouseReleased(x, y, button);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		int dx = key == InputConstants.KEY_LEFT ? -1 : key == InputConstants.KEY_RIGHT ? 1 : 0;
		int dy = key == InputConstants.KEY_UP ? -1 : key == InputConstants.KEY_DOWN ? 1 : 0;
		return nudge(dx, dy) || super.keyPressed(key, scanCode, modifiers);
	}
	*///?}

	private boolean clicked(double x, double y, int button) {
		OsdElement e = elementAt(x, y);
		if (button == RIGHT && e != null) {
			Placement p = OsdStore.get().placement(e);
			p.enabled = !p.enabled;
			selected = e;
			return true;
		}
		if (button == LEFT) {
			selected = e;
			if (e != null) {
				OsdRenderer.Box b = boxes.get(e);
				dragging = e;
				grabDx = x - b.x0();
				grabDy = y - b.y0();
				return true;
			}
		}
		return false;
	}

	private boolean dragged(double x, double y, boolean free) {
		if (dragging == null) {
			return false;
		}
		int left = (int) Math.round(x - grabDx);
		int top = (int) Math.round(y - grabDy);
		if (!free) {
			left = Math.round(left / (float) GRID) * GRID;
			top = Math.round(top / (float) GRID) * GRID;
		}
		moveTo(dragging, left, top);
		return true;
	}

	private boolean released() {
		if (dragging == null) {
			return false;
		}
		dragging = null;
		OsdStore.save();
		return true;
	}

	/** Arrow keys move the selected element by a pixel. */
	private boolean nudge(int dx, int dy) {
		if ((dx == 0 && dy == 0) || selected == null || !boxes.containsKey(selected)) {
			return false;
		}
		OsdRenderer.Box b = boxes.get(selected);
		moveTo(selected, b.x0() + dx, b.y0() + dy);
		return true;
	}

	/** Stores a new top-left pixel position as normalized anchor coordinates. */
	private void moveTo(OsdElement e, int left, int top) {
		OsdRenderer.Box b = boxes.get(e);
		int w = b.x1() - b.x0();
		int h = b.y1() - b.y0();
		left = Math.max(0, Math.min(width - w, left));
		top = Math.max(0, Math.min(height - h, top));
		Placement p = OsdStore.get().placement(e);
		p.x = e.anchorX(left, w, width);
		p.y = (double) top / height;
		boxes.put(e, new OsdRenderer.Box(left, top, left + w, top + h));
	}

	@Override
	public void removed() {
		OsdStore.save();
	}

	@Override
	protected boolean showTitle() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	/** For tests: the current on-screen box of an element. */
	public OsdRenderer.@Nullable Box boxOf(OsdElement e) {
		return boxes.get(e);
	}
}
