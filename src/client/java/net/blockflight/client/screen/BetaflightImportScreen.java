package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.betaflight.CliDump;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.render.Gfx;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.DroneProfile;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * Fly here as on the real quad: its rates, throttle curve and OSD layout, out of the text that Betaflight's CLI prints for "diff all" ({@link CliDump}). The pilot copies
 * that and pastes it here.
 */
public class BetaflightImportScreen extends FpvBaseScreen {
	private static final int COLUMN = 152;
	private static final int GAP = 8;
	private static final int TOP = 28;
	private static final int ROW = 24;
	private static final int LINE = 10;
	private static final int TITLE = 0xFFFFD060;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int ASIDE = 0xFFB0B0B0;
	private static final int PROBLEM = 0xFFFF7070;

	private record Line(FormattedCharSequence text, int color) {
	}

	private @Nullable CliDump dump;
	/** The rate profile to take. */
	private int profile;
	private boolean rates = true;
	private boolean osd = true;
	private boolean channel = true;
	private final List<Line> lines = new ArrayList<>();

	public BetaflightImportScreen(@Nullable Screen parent) {
		super(Component.literal("Import from Betaflight"), parent);
	}

	/** Looks at the text the pilot has copied. */
	public void read(String text) {
		dump = CliDump.parse(text);
		profile = dump.activeRateProfile();
		rebuildWidgets();
	}

	private boolean usable() {
		return dump != null && dump.problem() == null;
	}

	@Override
	protected void init() {
		int x = width / 2 - COLUMN - GAP / 2;
		int y = TOP;
		addRenderableWidget(Button.builder(Component.literal("Paste what you've copied"), b -> read(Minecraft.getInstance().keyboardHandler.getClipboard()))
			.bounds(x, y, COLUMN, 20).build());
		Button take = Button.builder(Component.literal("Import"), b -> take()).bounds(x, height - 28, COLUMN, 20).build();
		take.active = false;
		if (usable()) {
			y += ROW;
			if (dump.rateProfiles().size() > 1) {
				addRenderableWidget(Gfx.<Integer>cycleButton(this::profileName, profile).withValues(dump.rateProfiles())
					.create(x, y, COLUMN, 20, Component.literal("Rate profile"), (b, v) -> {
						profile = v;
						describe();
					}));
				y += ROW;
			}
			CycleButton<Boolean> r = addRenderableWidget(CycleButton.onOffBuilder(rates).create(x, y, COLUMN, 20, Component.literal("Rates & throttle"), (b, on) -> {
				rates = on;
				take.active = anything();
			}));
			r.setTooltip(Tooltip.create(Component.literal("Makes a new drone profile. Camera, field of view and the rest are those of the profile you have now.")));
			y += ROW;
			if (dump.hasOsd()) {
				CycleButton<Boolean> o = addRenderableWidget(CycleButton.onOffBuilder(osd).create(x, y, COLUMN, 20, Component.literal("OSD layout"), (b, on) -> {
					osd = on;
					take.active = anything();
				}));
				o.setTooltip(Tooltip.create(Component.literal("What is shown and where, and the units. What only Blockflight has (range, payload, props...) makes room if it has to. "
					+ "Your present layout is kept in " + OsdStore.BEFORE_IMPORT + ".")));
				y += ROW;
			}
			if (dump.videoChannel() >= 0) {
				addRenderableWidget(CycleButton.onOffBuilder(channel)
					.create(x, y, COLUMN, 20, Component.literal("Video channel " + DroneEntity.channelName(dump.videoChannel())), (b, on) -> {
						channel = on;
						take.active = anything();
					}));
			}
			take.active = anything();
		}
		addRenderableWidget(take);
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(x + COLUMN + GAP, height - 28, COLUMN, 20).build());
		describe();
	}

	private Component profileName(int n) {
		String name = dump == null ? "" : dump.rateProfileName(n);
		return Component.literal(name.isEmpty() ? String.valueOf(n + 1) : n + 1 + " " + name);
	}

	/** Whether there's something to import with these switches. */
	private boolean anything() {
		return usable() && (rates || osd && dump.hasOsd() || channel && dump.videoChannel() >= 0);
	}

	// ------------------------------------------------------------------ what's in it

	private void describe() {
		lines.clear();
		if (!usable()) {
			if (dump != null) {
				say(dump.problem(), PROBLEM);
				space();
			}
			say("Fly here with the rates and the OSD of your real quad:", TITLE);
			space();
			say("1. Connect it to the Betaflight App and open the CLI.", TEXT);
			say("2. Type: diff all", TEXT);
			say("3. Copy all of the text that comes.", TEXT);
			say("4. Press the button on the left.", TEXT);
			return;
		}
		say(dump.craftName().isEmpty() ? "Your quad" : dump.craftName(), TITLE);
		say(dump.version().isEmpty() ? "Without its first lines, taken for Betaflight 4.3 or newer" : "Betaflight " + dump.version(), ASIDE);
		space();
		DroneProfile p = new DroneProfile();
		dump.applyRates(p, profile);
		say(p.rateType.displayName + " rates: roll " + CliDump.fastest(p, p.rollRates) + ", pitch " + CliDump.fastest(p, p.pitchRates) + ", yaw " + CliDump.fastest(p, p.yawRates)
			+ " deg/s", TEXT);
		say(String.format("Throttle mid %.2f, expo %.2f", p.throttleMid, p.throttleExpo) + (p.throttleLimit < 1 ? String.format(", limit %.0f%%", p.throttleLimit * 100) : ""), TEXT);
		say(dump.hasOsd() ? "OSD: " + dump.osdElements() + " elements, " + (dump.osdIsHd() ? "digital" : "analog") : "No OSD layout in it", TEXT);
		space();
		say("Not taken over: " + String.join("; ", dump.leftOut(profile)), ASIDE);
	}

	private void say(String text, int color) {
		for (FormattedCharSequence line : font.split(Component.literal(text), COLUMN)) lines.add(new Line(line, color));
	}

	private void space() {
		lines.add(new Line(FormattedCharSequence.EMPTY, TEXT));
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		int y = TOP + 2;
		for (Line line : lines) {
			if (y + LINE > height - 32) break;
			Gfx.text(g, font, line.text, width / 2 + GAP / 2, y, line.color, true);
			y += LINE;
		}
	}

	// ------------------------------------------------------------------ taking it over

	private void take() {
		if (!anything()) return;
		if (rates) {
			DroneProfile p = ProfileStore.active().copy();
			p.name = dump.craftName().isEmpty() ? "Betaflight quad" : dump.craftName();
			dump.applyRates(p, profile);
			ProfileStore.add(p);
		}
		if (osd && dump.hasOsd()) {
			OsdStore.keepBeforeImport();
			dump.applyOsd(OsdStore.get());
			OsdStore.save();
		}
		if (channel && dump.videoChannel() >= 0) {
			ClientConfig.get().videoChannel = dump.videoChannel();
		}
		ClientConfig.save();
		onClose();
	}
}
