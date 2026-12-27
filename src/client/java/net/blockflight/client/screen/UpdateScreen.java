package net.blockflight.client.screen;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.render.Gfx;
import net.blockflight.platform.Platform;
import net.blockflight.update.Release;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/** A newer version of the mod is out. Comes before the title screen, once per start. */
public class UpdateScreen extends FpvBaseScreen {
	/** As wide as the Blockflight menu. */
	private static final int WIDTH = 264;
	/** Height of all of it, from the headline to the last button. */
	private static final int HEIGHT = 112;
	/** The buttons only work after this many ticks, so that a click meant for the title screen doesn't hit them. */
	private static final int WAIT_TICKS = 10;

	private final Release release;
	private final Component have = Component.translatable("screen.blockflight.update.have", Platform.modVersion().split("\\+")[0]);
	private final Component how = Component.translatable("screen.blockflight.update.how");
	private int age;

	public UpdateScreen(@Nullable Screen parent, Release release) {
		super(Component.translatable("screen.blockflight.update", release.version()), parent);
		this.release = release;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	@Override
	protected void init() {
		int x = (width - WIDTH) / 2;
		int y = top() + HEIGHT - 44;
		int half = (WIDTH - 4) / 2;
		button("download", x, y, half, () -> Gfx.openLink(this, release.jar()));
		button("later", x + half + 4, y, half, this::onClose);
		button("skip", x, y + 24, WIDTH, () -> {
			ClientConfig.get().skippedUpdate = release.version();
			ClientConfig.save();
			onClose();
		});
	}

	private void button(String name, int x, int y, int w, Runnable press) {
		Button b = Button.builder(Component.translatable("screen.blockflight.update." + name), btn -> press.run()).bounds(x, y, w, 20).build();
		b.active = age >= WAIT_TICKS;
		addRenderableWidget(b);
	}

	@Override
	public void tick() {
		if (++age == WAIT_TICKS) rebuildWidgets();
	}

	@Override
	protected boolean showTitle() {
		return false; // (drawn bigger, below)
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		int y = top();
		Gfx.push(g);
		Gfx.translate(g, width / 2, y);
		Gfx.scale(g, 2, 2);
		Gfx.centered(g, font, title, 0, 0, 0xFFFFD060);
		Gfx.pop(g);
		Gfx.centered(g, font, have, width / 2, y + 24, 0xFFFFFFFF);
		y += 40;
		for (FormattedCharSequence line : font.split(how, WIDTH)) {
			Gfx.centered(g, font, line, width / 2, y, 0xFFFFFFFF);
			y += 10;
		}
	}
}
