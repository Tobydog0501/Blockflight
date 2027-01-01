package net.blockflight.client.screen;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.blockflight.client.config.ControllerStore;
import net.blockflight.client.input.Device;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.rc.AxisCalibration;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ChannelDetector;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.StickMode;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Step-by-step controller calibration:
 * device -> endpoints -> centers -> throttle/yaw/pitch/roll detection -> stick mode -> review.
 */
public class CalibrationScreen extends FpvBaseScreen {
	private enum Step { DEVICE, ENDPOINTS, CENTERS, THROTTLE, YAW, PITCH, ROLL, MODE, REVIEW }

	private static final Channel[] DETECT_ORDER = {Channel.THROTTLE, Channel.YAW, Channel.PITCH, Channel.ROLL};
	private static final double HOLD_SECONDS = 0.4;
	/** How far (of the raw range -1..1) an axis must have moved to count as one of the two sticks' four. */
	private static final float STICK_SPAN = 1.2F;
	private static final int STICK_AXES = 4;

	private Step step = Step.DEVICE;
	/** Working copy; only saved on "Save". */
	private ControllerProfile work;
	private @Nullable Device device;

	// Endpoints
	private float[] minSeen = new float[0];
	private float[] maxSeen = new float[0];
	private @Nullable Button endpointsNext;
	// Channel detection
	private float[] rest = new float[0];
	private int detectedAxis = -1;
	private float detectedValue;
	private long holdStart;
	private boolean waitRelease;
	// Mode detection
	private final Set<Channel> movedOnLeft = EnumSet.noneOf(Channel.class);
	private final double[] modeMin = new double[4];
	private final double[] modeMax = new double[4];
	private @Nullable StickMode detectedMode;
	private @Nullable String message;

	public CalibrationScreen(@Nullable Screen parent) {
		super(Component.literal("Controller Calibration"), parent);
	}

	@Override
	protected void init() {
		JoystickManager js = JoystickManager.get();
		if (device == null) {
			device = js.active();
			resetWork();
		}
		int cx = width / 2;
		int bottom = height - 28;
		switch (step) {
			case DEVICE -> {
				int y = 56;
				for (Device d : js.devices()) {
					String label = (d.equals(device) ? "> " : "") + d.name();
					addRenderableWidget(Button.builder(Component.literal(label), b -> {
						js.select(d);
						device = d;
						resetWork();
						rebuildWidgets();
					}).bounds(cx - 120, y, 240, 20).build());
					y += 22;
					if (y > height - 120) break;
				}
				addRenderableWidget(Button.builder(Component.literal("Auto-detect"), b -> {
					js.autoSelect();
					device = js.active();
					resetWork();
					rebuildWidgets();
				}).bounds(cx - 120, y + 4, 240, 20).build());
				Button next = addRenderableWidget(Button.builder(Component.literal(device != null && device.isKeyboard() ? "Review" : "Start calibration"), b -> {
					if (device != null && device.isKeyboard()) {
						go(Step.REVIEW);
					} else {
						go(Step.ENDPOINTS);
					}
				}).bounds(cx + 2, bottom, 118, 20).build());
				next.active = device != null;
				addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(cx - 120, bottom, 118, 20).build());
				if (device != null && !device.isKeyboard()) {
					addRenderableWidget(Button.builder(Component.literal("Review current"), b -> go(Step.REVIEW)).bounds(cx - 60, bottom - 24, 120, 20).build());
				}
			}
			case ENDPOINTS -> {
				Button next = addRenderableWidget(Button.builder(Component.literal("Next"), b -> {
					for (int i = 0; i < minSeen.length; i++) {
						AxisCalibration c = work.calibration(i);
						c.min = minSeen[i];
						c.max = maxSeen[i];
						c.center = (minSeen[i] + maxSeen[i]) / 2;
					}
					go(Step.CENTERS);
				}).bounds(cx + 2, bottom, 118, 20).build());
				// Without the sticks' ends the axes would read zero for good.
				next.active = sticksMoved() >= STICK_AXES;
				endpointsNext = next;
				addRenderableWidget(Button.builder(Component.literal("Restart"), b -> go(Step.ENDPOINTS)).bounds(cx - 120, bottom, 118, 20).build());
			}
			case CENTERS -> {
				addRenderableWidget(Button.builder(Component.literal("Sticks are centered"), b -> {
					float[] axes = JoystickManager.get().axes();
					for (int i = 0; i < axes.length; i++) {
						AxisCalibration c = work.calibration(i);
						c.center = clamp(axes[i], c.min, c.max) == axes[i] ? axes[i] : (c.min + c.max) / 2;
					}
					work.channelAxis.clear();
					go(Step.THROTTLE);
				}).bounds(cx - 80, bottom, 160, 20).build());
			}
			case THROTTLE, YAW, PITCH, ROLL -> {
				addRenderableWidget(Button.builder(Component.literal("Start over"), b -> go(Step.ENDPOINTS)).bounds(cx - 120, bottom, 118, 20).build());
				addRenderableWidget(Button.builder(Component.literal("Skip to review"), b -> go(Step.REVIEW)).bounds(cx + 2, bottom, 118, 20).build());
			}
			case MODE -> {
				for (StickMode m : StickMode.values()) {
					int i = m.number - 1;
					addRenderableWidget(Button.builder(Component.literal("Mode " + m.number), b -> {
						work.stickMode = m.number;
						go(Step.REVIEW);
					}).bounds(cx - 122 + i * 61, bottom - 24, 58, 20).build());
				}
				Button accept = addRenderableWidget(Button.builder(Component.literal("Use detected mode"), b -> {
					if (detectedMode != null) work.stickMode = detectedMode.number;
					go(Step.REVIEW);
				}).bounds(cx - 80, bottom, 160, 20).build());
				accept.active = detectedMode != null;
			}
			case REVIEW -> initReview(cx, bottom);
		}
	}

	private void initReview(int cx, int bottom) {
		int x = cx - 155;
		int y = 52;
		for (Channel ch : Channel.values()) {
			int axis = work.axisFor(ch);
			addRenderableWidget(Button.builder(Component.literal(axis < 0 ? "-" : "Ch" + (axis + 1)), b -> {
				// Click to cycle the axis assigned to this channel.
				float[] axes = JoystickManager.get().axes();
				int n = Math.max(axes.length, 4);
				work.channelAxis.put(ch, (work.axisFor(ch) + 1) % n);
				rebuildWidgets();
			}).bounds(x + 60, y, 40, 18).build());
			if (axis >= 0) {
				AxisCalibration cal = work.calibration(axis);
				addRenderableWidget(CycleButton.onOffBuilder(cal.invert).create(x + 236, y, 74, 18, Component.literal("Invert"),
					(btn, val) -> cal.invert = val));
			}
			y += 24;
		}
		addRenderableWidget(new DeadbandSlider(x, y + 4));
		addRenderableWidget(Gfx.<StickMode>cycleButton(m -> Component.literal("Mode " + m.number), work.mode())
			.withValues(java.util.List.of(StickMode.values()))
			.create(x + 160, y + 4, 150, 20, Component.literal("Stick mode"), (btn, m) -> work.stickMode = m.number));

		addRenderableWidget(Button.builder(Component.literal("Recalibrate"), b -> go(Step.DEVICE)).bounds(cx - 120, bottom, 78, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx - 39, bottom, 78, 20).build());
		Button save = addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
			work.calibrated = true;
			ControllerStore.put(work);
			onClose();
		}).bounds(cx + 42, bottom, 78, 20).build());
		save.active = allAssigned();
	}

	/** How many axes have been moved over most of their range (at most the four of the sticks). */
	private int sticksMoved() {
		int moved = 0;
		for (int i = 0; i < minSeen.length; i++) {
			if (maxSeen[i] - minSeen[i] >= STICK_SPAN) moved++;
		}
		return Math.min(STICK_AXES, moved);
	}

	private double deadband() {
		int axis = work.axisFor(Channel.ROLL);
		return axis >= 0 ? work.calibration(axis).deadband : 0.0;
	}

	private boolean allAssigned() {
		for (Channel c : Channel.values()) {
			if (work.axisFor(c) < 0) return false;
		}
		return true;
	}

	private void resetWork() {
		work = new ControllerProfile();
		if (device != null) {
			ControllerProfile saved = JoystickManager.get().profile();
			work.guid = device.guid();
			work.name = device.name();
			if (saved != null && saved.guid.equals(device.guid())) {
				// Start from the saved calibration so "Review current" shows it.
				work.stickMode = saved.stickMode;
				work.channelAxis.putAll(saved.channelAxis);
				for (AxisCalibration c : saved.axes) work.axes.add(c.copy());
				work.bindings.putAll(saved.bindings);
				work.replaySpeedAxis = saved.replaySpeedAxis;
				work.replaySpeedReversed = saved.replaySpeedReversed;
			}
		}
	}

	private void go(Step next) {
		step = next;
		float[] axes = JoystickManager.get().axes();
		message = null;
		switch (next) {
			case ENDPOINTS -> {
				minSeen = axes.clone();
				maxSeen = axes.clone();
			}
			case THROTTLE, YAW, PITCH, ROLL -> {
				rest = axes.clone();
				detectedAxis = -1;
				waitRelease = false;
			}
			case MODE -> {
				movedOnLeft.clear();
				detectedMode = null;
				for (Channel c : Channel.values()) {
					double v = value(c, axes);
					modeMin[c.ordinal()] = v;
					modeMax[c.ordinal()] = v;
				}
			}
			default -> {
			}
		}
		rebuildWidgets();
	}

	@Override
	public void tick() {
		float[] axes = JoystickManager.get().axes();
		switch (step) {
			case ENDPOINTS -> {
				if (minSeen.length != axes.length) {
					minSeen = axes.clone();
					maxSeen = axes.clone();
				}
				for (int i = 0; i < axes.length; i++) {
					minSeen[i] = Math.min(minSeen[i], axes[i]);
					maxSeen[i] = Math.max(maxSeen[i], axes[i]);
				}
				if (endpointsNext != null) endpointsNext.active = sticksMoved() >= STICK_AXES;
			}
			case THROTTLE, YAW, PITCH, ROLL -> tickDetect(axes);
			case MODE -> tickMode(axes);
			default -> {
			}
		}
	}

	private Channel detectChannel() {
		return DETECT_ORDER[step.ordinal() - Step.THROTTLE.ordinal()];
	}

	private void tickDetect(float[] axes) {
		if (rest.length != axes.length) {
			rest = axes.clone();
			return;
		}
		if (waitRelease) {
			if (Math.abs(axes[detectedAxis] - rest[detectedAxis]) < 0.25) {
				int next = step.ordinal() + 1;
				go(Step.values()[next]);
			}
			return;
		}
		Set<Integer> exclude = new HashSet<>(work.channelAxis.values());
		int axis = ChannelDetector.pickAxis(rest, axes, exclude, 0.6);
		if (axis != detectedAxis) {
			detectedAxis = axis;
			holdStart = System.currentTimeMillis();
			return;
		}
		if (axis >= 0 && System.currentTimeMillis() - holdStart > HOLD_SECONDS * 1000) {
			Channel ch = detectChannel();
			AxisCalibration cal = work.calibration(axis);
			detectedValue = axes[axis];
			if (ch == Channel.THROTTLE) {
				cal.invert = detectedValue < (cal.min + cal.max) / 2;
			} else {
				cal.invert = ChannelDetector.needsInvert(cal, detectedValue);
			}
			work.channelAxis.put(ch, axis);
			waitRelease = true;
		}
	}

	private double value(Channel c, float[] axes) {
		double v = work.read(c, axes);
		return c == Channel.THROTTLE ? v * 2 - 1 : v;
	}

	private void tickMode(float[] axes) {
		for (Channel c : Channel.values()) {
			double v = value(c, axes);
			modeMin[c.ordinal()] = Math.min(modeMin[c.ordinal()], v);
			modeMax[c.ordinal()] = Math.max(modeMax[c.ordinal()], v);
			if (modeMax[c.ordinal()] - modeMin[c.ordinal()] > 1.2) movedOnLeft.add(c);
		}
		StickMode m = StickMode.detectFromLeftStick(movedOnLeft);
		if (m != detectedMode) {
			detectedMode = m;
			message = m == null && movedOnLeft.size() > 2
				? "Too many channels moved - press a Mode button, or start over and move only the left stick."
				: null;
			rebuildWidgets();
		}
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		float[] axes = JoystickManager.get().axes();
		int cx = width / 2;
		String stepText = "Step " + (step.ordinal() + 1) + " / " + Step.values().length;
		Gfx.centered(g, font, stepText, cx, 22, 0xFF909090);
		switch (step) {
			case DEVICE -> {
				prompt(g, device != null && device.isKeyboard()
					? "W/S: throttle. The mouse turns and tilts the drone, A/D tilts it sideways."
					: "Choose your radio. On EdgeTX, plug in USB and pick \"USB Joystick (HID)\".");
				drawRawAxes(g, axes, height - 110, false);
			}
			case ENDPOINTS -> {
				int moved = sticksMoved();
				prompt(g, moved < STICK_AXES
					? "Move BOTH sticks in full circles and flip every switch (" + moved + " of " + STICK_AXES + " stick axes done)."
					: "Got both sticks. Flip every switch too, then press Next.");
				drawRawAxes(g, axes, 60, true);
			}
			case CENTERS -> {
				prompt(g, "Let the sticks spring back to center (throttle anywhere), then confirm.");
				drawRawAxes(g, axes, 60, true);
			}
			case THROTTLE, YAW, PITCH, ROLL -> {
				Channel ch = detectChannel();
				String dir = switch (ch) {
					case THROTTLE -> "THROTTLE fully UP";
					case YAW -> "YAW fully RIGHT";
					case PITCH -> "PITCH fully FORWARD (up)";
					case ROLL -> "ROLL fully RIGHT";
				};
				prompt(g, waitRelease ? "Got it: Ch" + (detectedAxis + 1) + ". Now release the stick." : "Push " + dir + " and hold it.");
				drawRawAxes(g, axes, 60, false);
			}
			case MODE -> {
				prompt(g, detectedMode != null
					? "Detected Mode " + detectedMode.number + " (" + detectedMode.leftVertical.displayName + " + " + detectedMode.leftHorizontal.displayName + " on the left)."
					: "Move ONLY the LEFT stick in full circles.");
				if (message != null) Gfx.centered(g, font, message, cx, 48, 0xFFFF7070);
				int y = 64;
				for (Channel c : Channel.values()) {
					boolean moved = movedOnLeft.contains(c);
					Gfx.text(g, font, c.displayName, cx - 100, y + 2, moved ? 0xFF70FF70 : 0xFFFFFFFF, true);
					bipolarBar(g, cx - 40, y, 140, 10, value(c, axes), moved ? 0xFF40C040 : 0xFF4080FF);
					y += 16;
				}
			}
			case REVIEW -> extractReview(g, axes);
		}
	}

	//? if >=26.1 {
	private void extractReview(GuiGraphicsExtractor g, float[] axes) {
	//?} else {
	/*private void extractReview(GuiGraphics g, float[] axes) {
	*///?}
		int cx = width / 2;
		int x = cx - 155;
		int y = 52;
		prompt(g, allAssigned() ? "Check that each bar follows its stick in the right direction, then Save." : "Assign all four channels first.");
		for (Channel ch : Channel.values()) {
			Gfx.text(g, font, ch.displayName, x, y + 5, 0xFFFFFFFF, true);
			if (work.axisFor(ch) >= 0) {
				double v = work.read(ch, axes);
				if (ch == Channel.THROTTLE) {
					unipolarBar(g, x + 106, y + 4, 124, 10, v, 0xFF40C040);
				} else {
					bipolarBar(g, x + 106, y + 4, 124, 10, v, 0xFF4080FF);
				}
			}
			y += 24;
		}
		if (allAssigned()) {
			StickMode m = work.mode();
			int sy = y + 60;
			OsdRenderer.drawStick(g, cx - 40, sy, value(m.leftHorizontal, axes), value(m.leftVertical, axes));
			OsdRenderer.drawStick(g, cx + 40, sy, value(m.rightHorizontal, axes), value(m.rightVertical, axes));
			Gfx.centered(g, font, "Mode " + m.number, cx, sy + 20, 0xFF909090);
		}
	}

	//? if >=26.1 {
	private void prompt(GuiGraphicsExtractor g, String text) {
		g.centeredText(font, text, width / 2, 36, 0xFFFFD060);
	//?} else {
	/*private void prompt(GuiGraphics g, String text) {
		g.drawCenteredString(font, text, width / 2, 36, 0xFFFFD060);
	*///?}
	}

	//? if >=26.1 {
	private void drawRawAxes(GuiGraphicsExtractor g, float[] axes, int top, boolean showRange) {
	//?} else {
	/*private void drawRawAxes(GuiGraphics g, float[] axes, int top, boolean showRange) {
	*///?}
		int cx = width / 2;
		int y = top;
		for (int i = 0; i < axes.length && y < height - 40; i++) {
			String label = "Ch" + (i + 1);
			for (Channel c : Channel.values()) {
				if (work.axisFor(c) == i) label += " " + c.displayName;
			}
			Gfx.text(g, font, label, cx - 150, y + 1, 0xFFFFFFFF, true);
			int bx = cx - 60;
			int bw = 200;
			bipolarBar(g, bx, y, bw, 9, axes[i], 0xFF4080FF);
			if (showRange && step == Step.ENDPOINTS && i < minSeen.length) {
				int lo = bx + bw / 2 + (int) Math.round(minSeen[i] * (bw / 2 - 1));
				int hi = bx + bw / 2 + (int) Math.round(maxSeen[i] * (bw / 2 - 1));
				g.fill(lo, y - 1, lo + 1, y + 10, 0xFFFFD060);
				g.fill(hi, y - 1, hi + 1, y + 10, 0xFFFFD060);
			}
			y += 13;
		}
		if (axes.length == 0) {
			Gfx.centered(g, font, "No axes - is the radio connected?", cx, y, 0xFFFF7070);
		}
	}

	// A named class, not an anonymous one: the JDK 17 javac on CI rejects this slider as an anonymous class in the
	// 1.20.1 build ("variable o is already defined").
	private final class DeadbandSlider extends AbstractSliderButton {
		DeadbandSlider(int x, int y) {
			super(x, y, 150, 20, Component.empty(), deadband() / 0.2);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(String.format("Stick deadband: %.0f%%", value * 20)));
		}

		@Override
		protected void applyValue() {
			for (Channel ch : new Channel[] {Channel.ROLL, Channel.PITCH, Channel.YAW}) {
				int axis = work.axisFor(ch);
				if (axis >= 0) work.calibration(axis).deadband = value * 0.2;
			}
		}
	}
}
