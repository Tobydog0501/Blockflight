package net.blockflight.client.screen;

import net.blockflight.client.render.Gfx;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A scrollable list of sliders / toggles. Subclasses may draw a panel on the right. */
public class SettingsScreen extends FpvBaseScreen {
	protected static final int ROW = 24;
	protected static final int TOP = 32;
	/** Room for the label in front of a text field. */
	private static final int TEXT_LABEL = 70;

	private Supplier<List<Setting>> settingsFactory;
	private final Runnable onSave;
	protected List<Setting> settings = new ArrayList<>();
	private int scroll;
	private final WheelSteps wheel = new WheelSteps();
	protected int listX;
	protected int listWidth = 220;
	protected int panelWidth;

	public SettingsScreen(Component title, @Nullable Screen parent, Supplier<List<Setting>> settings, Runnable onSave, int panelWidth) {
		super(title, parent);
		this.settingsFactory = settings;
		this.onSave = onSave;
		this.panelWidth = panelWidth;
	}

	/** For subclasses whose settings list needs `this` (set in the constructor after super()). */
	protected void setFactory(Supplier<List<Setting>> factory) {
		this.settingsFactory = factory;
	}

	protected int bottom() {
		return height - 36;
	}

	@Override
	protected void init() {
		settings = settingsFactory.get();
		int total = listWidth + (panelWidth > 0 ? panelWidth + 16 : 0);
		listX = width / 2 - total / 2;
		int maxScroll = Math.max(0, settings.size() * ROW - (bottom() - TOP));
		scroll = (int) clamp(scroll, 0, maxScroll);
		int y = TOP - scroll;
		for (Setting s : settings) {
			if (y >= TOP - 2 && y + 20 <= bottom()) {
				addRow(s, listX, y);
			}
			y += ROW;
		}
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	private void addRow(Setting s, int x, int y) {
		// Headers and info lines are drawn, not widgets. (An instanceof chain: Minecraft 1.20.1 runs on Java 17.)
		if (s instanceof Setting.Number n) {
			var slider = addRenderableWidget(new NumberSlider(x, y, listWidth, 20, n));
			if (!n.tooltip().isEmpty()) slider.setTooltip(Tooltip.create(Component.literal(n.tooltip())));
		} else if (s instanceof Setting.Toggle t) {
			var btn = addRenderableWidget(CycleButton.onOffBuilder(t.get().getAsBoolean())
				.create(x, y, listWidth, 20, Component.literal(t.label()), (b, v) -> t.set().accept(v)));
			if (!t.tooltip().isEmpty()) btn.setTooltip(Tooltip.create(Component.literal(t.tooltip())));
		} else if (s instanceof Setting.Choice<?> c) {
			addChoice(c, x, y);
		} else if (s instanceof Setting.Text t) {
			EditBox box = addRenderableWidget(new EditBox(font, x + TEXT_LABEL, y + 1, listWidth - TEXT_LABEL - 1, 18, Component.literal(t.label())));
			box.setMaxLength(1000);
			box.setHint(Component.literal(t.hint()).withStyle(ChatFormatting.DARK_GRAY));
			box.setValue(t.get().get());
			box.setResponder(t.set());
			if (!t.tooltip().isEmpty()) box.setTooltip(Tooltip.create(Component.literal(t.tooltip())));
		} else if (s instanceof Setting.Button b) {
			addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal(b.label()), btn -> b.onPress().run())
				.bounds(x, y, listWidth, 20).build());
		}
	}

	private <T> void addChoice(Setting.Choice<T> c, int x, int y) {
		var btn = addRenderableWidget(Gfx.<T>cycleButton(v -> Component.literal(c.name().apply(v)), c.get().get())
			.withValues(c.values())
			.create(x, y, listWidth, 20, Component.literal(c.label()), (b, v) -> {
				c.set().accept(v);
				if (c.rebuild()) rebuildWidgets();
			}));
		if (!c.tooltip().isEmpty()) btn.setTooltip(Tooltip.create(Component.literal(c.tooltip())));
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (x >= listX && x <= listX + listWidth) {
			scroll -= wheel.whole(scrollY * ROW);
			rebuildWidgets();
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		int y = TOP - scroll;
		for (Setting s : settings) {
			if (s instanceof Setting.Header h && y >= TOP - 2 && y + 20 <= bottom()) {
				Gfx.centered(g, font, h.label(), listX + listWidth / 2, y + 8, 0xFFFFD060);
			}
			if (s instanceof Setting.Text t && y >= TOP - 2 && y + 20 <= bottom()) {
				Gfx.text(g, font, t.label(), listX + 4, y + 6, 0xFFFFFFFF, true);
			}
			if (s instanceof Setting.Info i && y >= TOP - 2 && y + 20 <= bottom()) {
				Gfx.text(g, font, i.label(), listX + 4, y + 6, 0xFFB0B0B0, true);
				Gfx.text(g, font, i.value(), listX + listWidth - 4 - font.width(i.value()), y + 6, 0xFFFFFFFF, true);
			}
			y += ROW;
		}
		int maxScroll = Math.max(0, settings.size() * ROW - (bottom() - TOP));
		if (maxScroll > 0) {
			int trackH = bottom() - TOP;
			int barH = Math.max(12, trackH * trackH / (settings.size() * ROW));
			int barY = TOP + (int) ((trackH - barH) * (scroll / (double) maxScroll));
			g.fill(listX + listWidth + 3, barY, listX + listWidth + 5, barY + barH, 0xFF909090);
		}
		if (panelWidth > 0) {
			extractPanel(g, listX + listWidth + 16, TOP, panelWidth, bottom() - TOP);
		}
	}

	/** Override to draw something to the right of the list (graphs, stats). */
	//? if >=26.1 {
	protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
	}

	@Override
	public void removed() {
		onSave.run();
	}

	/** Slider bound to a {@link Setting.Number}. */
	private static final class NumberSlider extends AbstractSliderButton {
		private final Setting.Number n;

		NumberSlider(int x, int y, int w, int h, Setting.Number n) {
			super(x, y, w, h, Component.empty(), (n.get().getAsDouble() - n.min()) / (n.max() - n.min()));
			this.n = n;
			updateMessage();
		}

		private double current() {
			double v = n.min() + value * (n.max() - n.min());
			if (n.step() > 0) v = Math.round(v / n.step()) * n.step();
			return Math.max(n.min(), Math.min(n.max(), v));
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(n.label() + ": " + String.format(n.format(), current())));
		}

		@Override
		protected void applyValue() {
			n.set().accept(current());
		}
	}
}
