package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.blockflight.client.render.Gfx;
import net.blockflight.physics.Battery;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.Frame;
import net.blockflight.physics.FrameSpec;
import net.blockflight.physics.Vtx;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.network.chat.Component;

/**
 * One frame's hardware in the server rules (part of {@link ServerRulesScreen}, which sends the changes when it
 * closes). Read-only for players who can't change the rules.
 */
public class FrameRulesScreen extends SettingsScreen {
	private final Map<String, FrameSpec> frames;
	private final Frame frame;
	private final boolean canEdit;

	public FrameRulesScreen(ServerRulesScreen parent, Map<String, FrameSpec> frames, Frame frame, boolean canEdit) {
		super(Component.literal("Server Rules - " + frame.label + " frame"), parent, null, () -> {
		}, 150);
		this.frames = frames;
		this.frame = frame;
		this.canEdit = canEdit;
		setFactory(this::settings);
	}

	/** The spec being edited (the parent's rules, changed in place). */
	private FrameSpec spec() {
		return frames.computeIfAbsent(frame.id, id -> FrameSpec.defaults(frame));
	}

	private List<Setting> settings() {
		FrameSpec p = spec();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Drone"));
		number(s, "Weight", () -> p.massGrams, v -> p.massGrams = v, 20, 5000, 5, "%.0f g", "All-up weight with the pack, without payload.");
		number(s, "Thrust per motor", () -> p.motorThrustGrams, v -> p.motorThrustGrams = v, 10, 10000, 10, "%.0f g", "");
		number(s, "Motor response", () -> p.motorResponseMs, v -> p.motorResponseMs = v, 5, 200, 1, "%.0f ms", "");
		number(s, "Rotation response", () -> p.angularResponseMs, v -> p.angularResponseMs = v, 5, 150, 1, "%.0f ms",
			"How fast the quad reaches the rotation rate the pilot commands (lower = snappier). A payload slows it further.");
		number(s, "Prop pitch speed", () -> p.propPitchSpeed, v -> p.propPitchSpeed = v, 5, 100, 1, "%.0f m/s", "");
		number(s, "Prop efficiency falloff", () -> p.propEfficiencyFalloff, v -> p.propEfficiencyFalloff = v, 0, 0.95, 0.01, "%.2f",
			"How much thrust is lost at the prop pitch speed.");
		number(s, "Air friction", () -> p.airFriction, v -> p.airFriction = v, 0.02, 3, 0.01, "%.2f", "");
		number(s, "Air grip", () -> p.airGrip, v -> p.airGrip = v, 0.5, 4, 0.05, "%.2f", "Resists sliding sideways, so the quad carves.");
		number(s, "Top drag", () -> p.topDrag, v -> p.topDrag = v, 0.5, 5, 0.05, "%.2f", "Air pushing through the props (falling and dives).");
		s.add(new Setting.Header("Collisions"));
		number(s, "Collision size", () -> p.hitboxSize, v -> p.hitboxSize = v, 0.05, 1.0, 0.01, "%.2f m",
			"How wide the drone is when it touches blocks. Arrows and bullets hit the drone you see, whatever this says.");
		number(s, "Bounciness", () -> p.bounciness, v -> p.bounciness = v, 0, 0.9, 0.01, "%.2f", "");
		number(s, "Crash threshold", () -> p.crashThreshold, v -> p.crashThreshold = v, 2, 60, 0.5, "%.1f m/s",
			"Impacts faster than this disarm the quad.");
		toggle(s, "Invincible", () -> p.invincible, v -> p.invincible = v, "Never crashes, disarms or breaks props on impact.");
		toggle(s, "Waterproof", () -> p.waterproof, v -> p.waterproof = v, "Flying into water doesn't disarm.");
		s.add(new Setting.Header("World"));
		number(s, "Gravity", () -> p.gravity, v -> p.gravity = v, 0, 30, 0.01, "%.2f m/s²", "");
		number(s, "Prop wash", () -> p.propWash, v -> p.propWash = v, 0, 1, 0.01, "%.2f", "Wobble when descending through its own prop wash.");
		s.add(new Setting.Header("LiPo"));
		toggle(s, "Battery drain", () -> p.batteryEnabled, v -> p.batteryEnabled = v,
			"Off: the pack never drains or sags. A LiPo still has to be in the drone to arm.");
		number(s, "Cells", () -> p.batteryCells, v -> p.batteryCells = (int) Math.round(v), 1, 8, 1, "%.0fS",
			"Cells in series. The frame's LiPo items take this.");
		number(s, "Capacity", () -> p.batteryCapacityMah, v -> p.batteryCapacityMah = v, 100, 12000, 50, "%.0f mAh", "");
		number(s, "Max current", () -> p.batteryMaxCurrentA, v -> p.batteryMaxCurrentA = v, 2, 300, 1, "%.0f A",
			"Current at full throttle. More current drains the pack faster.");
		number(s, "Internal resistance", () -> p.batteryResistanceMilliohm, v -> p.batteryResistanceMilliohm = v, 0, 200, 1, "%.0f mΩ",
			"Whole pack. Higher = more voltage sag when punching out.");
		s.add(new Setting.Header("Props"));
		toggle(s, "Prop damage", () -> p.propDamage, v -> p.propDamage = v,
			"Hard hits and shots damage props: less thrust, shaking, and a pull to the broken side. Off: a shot that hits a prop "
				+ "destroys the whole drone.");
		number(s, "Prop toughness", () -> p.propToughness, v -> p.propToughness = v, 1, 40, 0.5, "%.1f m/s",
			"Hits slower than this don't hurt the props.");
		s.add(new Setting.Header("Video"));
		String vtxTip = "The video transmitter this frame comes with. A better one can still be fitted as a part. Stronger ones "
			+ "lose less signal to walls and draw more from the pack.";
		s.add(canEdit
			? new Setting.Choice<>("Video transmitter", List.of(Vtx.values()), p::vtx, v -> p.vtx = v.id, v -> v.label, false, vtxTip)
			: new Setting.Info("Video transmitter", p.vtx().label));
		s.add(new Setting.Header("Payload"));
		number(s, "Max payload", () -> p.maxPayloadGrams, v -> p.maxPayloadGrams = v, 0, 5000, 100, "%.0f g",
			"Heaviest warhead or dropper load it can lift (a TNT is 300 g). 0 = no warheads or dropper. "
				+ "Lowering it doesn't take parts off drones that already carry them.");
		if (canEdit) {
			s.add(new Setting.Button("Reset this frame to defaults", () -> {
				frames.put(frame.id, FrameSpec.defaults(frame));
				rebuildWidgets();
			}));
		}
		return s;
	}

	private void toggle(List<Setting> s, String label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set,
		String tooltip) {
		ServerRulesScreen.toggle(s, canEdit, label, get, set, tooltip);
	}

	private void number(List<Setting> s, String label, java.util.function.DoubleSupplier get, java.util.function.DoubleConsumer set,
		double min, double max, double step, String format, String tooltip) {
		double v = get.getAsDouble();
		// A value typed into the file can be outside the slider's usual range: widen it rather than clamp it.
		ServerRulesScreen.number(s, canEdit, label, get, set, Math.min(min, v), Math.max(max, v), step, String.format(format, v), format, tooltip);
	}

	@Override
	//? if >=26.1 {
	protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
		FrameSpec spec = spec();
		DroneProfile p = spec.toProfile(frame.defaultHardware().name);
		int line = y + 4;
		Gfx.text(g, font, "Live numbers", x, line, 0xFFFFD060, true);
		line += 14;
		line = stat(g, x, w, line, "Thrust/weight", String.format("%.1f : 1", p.thrustToWeight()));
		line = stat(g, x, w, line, "Hover throttle", String.format("%.0f%%", 100 * DronePhysics.hoverMotorFraction(p)));
		if (spec.maxPayloadGrams > 0) {
			line = stat(g, x, w, line, "Hover, full load", String.format("%.0f%%", 100 * DronePhysics.hoverMotorFraction(p.withPayload(spec.maxPayloadGrams))));
		}
		line = stat(g, x, w, line, "Pack", p.batteryCells + "S " + Math.round(p.batteryCapacityMah) + " mAh");
		line = stat(g, x, w, line, "Full pack", String.format("%.1f V", p.batteryCells * Battery.cellVoltage(1.0)));
		line += 8;
		Gfx.wrap(g, font, Component.literal("Every " + frame.label + " drone entity flies this, with its pilot's own rates, throttle and "
			+ "camera. Freecam is not affected."), x, line, w, 0xFF909090);
	}

	//? if >=26.1 {
	private int stat(GuiGraphicsExtractor g, int x, int w, int y, String k, String v) {
	//?} else {
	/*private int stat(GuiGraphics g, int x, int w, int y, String k, String v) {
	*///?}
		Gfx.text(g, font, k, x, y, 0xFFB0B0B0, true);
		Gfx.text(g, font, v, x + w - font.width(v), y, 0xFFFFFFFF, true);
		return y + 12;
	}
}
