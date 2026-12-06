package net.blockflight.client.screen;

import net.blockflight.item.CreativeKamikazeDroneItem;
import net.blockflight.network.ModPayloads.SetBlastPowerC2S;
import net.blockflight.physics.KamikazePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/**
 * Sets the blast power (1..500) of the Creative Kamikaze Drone in the player's hand, with a slider or by typing the
 * number. Opened by right-clicking the drone.
 */
public class BlastPowerScreen extends FpvBaseScreen {
	private static final int MIN = KamikazePayload.MIN_POWER;
	private static final int MAX = KamikazePayload.CREATIVE_MAX_POWER;
	private static final int TEXT_COLOR = EditBox.DEFAULT_TEXT_COLOR;
	private static final int INVALID_COLOR = 0xFFFF5555;

	private final InteractionHand hand;
	private int power;
	private PowerSlider slider;
	private EditBox box;
	private Button done;
	/** Set while the slider writes the box, so the box doesn't write the slider back. */
	private boolean syncing;

	public BlastPowerScreen(InteractionHand hand, int power) {
		super(Component.literal("Creative Kamikaze Drone"), null);
		this.hand = hand;
		this.power = KamikazePayload.clamp(power, MAX);
	}

	/** For the drone currently in that hand. */
	public static BlastPowerScreen forHand(Player player, InteractionHand hand) {
		return new BlastPowerScreen(hand, CreativeKamikazeDroneItem.blastPower(player.getItemInHand(hand)));
	}

	/** The power Done sets: the slider's, or the last valid number typed. */
	public int power() {
		return power;
	}

	public EditBox powerBox() {
		return box;
	}

	public AbstractSliderButton slider() {
		return slider;
	}

	/** False while the box holds something that isn't a power (empty, 0, too big). */
	public boolean canApply() {
		return done.active;
	}

	@Override
	protected void init() {
		int cx = width / 2;
		int y = height / 2 - 20;
		slider = addRenderableWidget(new PowerSlider(cx - 100, y, 150, 20, power));
		box = addRenderableWidget(new EditBox(font, cx + 54, y, 46, 20, Component.literal("Blast power")));
		box.setMaxLength(String.valueOf(MAX).length());
		box.setValue(String.valueOf(power));
		box.setResponder(this::typed);
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(cx - 100, y + 74, 98, 20).build());
		done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			apply();
			onClose();
		}).bounds(cx + 2, y + 74, 98, 20).build());
	}

	private void typed(String text) {
		if (syncing) {
			return;
		}
		int typed = parse(text);
		boolean valid = typed >= MIN && typed <= MAX;
		box.setTextColor(valid ? TEXT_COLOR : INVALID_COLOR);
		done.active = valid;
		if (valid) {
			power = typed;
			slider.show(power);
		}
	}

	/** The number typed, or -1 if it isn't one. */
	private static int parse(String text) {
		if (text.isEmpty() || text.length() > 9) {
			return -1;
		}
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) < '0' || text.charAt(i) > '9') {
				return -1;
			}
		}
		return Integer.parseInt(text);
	}

	/** Sends the chosen power to the server, which sets it on the item. */
	public void apply() {
		if (ClientPlayNetworking.canSend(SetBlastPowerC2S.TYPE)) {
			ClientPlayNetworking.send(new SetBlastPowerC2S(hand == InteractionHand.OFF_HAND, power));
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
		int cx = width / 2;
		int y = height / 2 - 20;
		line(g, String.format("Payload: %.0f g (fixed)", KamikazePayload.CREATIVE_PAYLOAD_GRAMS), cx, y - 16, 0xFFFFFFFF);
		line(g, "Creeper 3 · TNT 4 · charged creeper 6", cx, y + 28, 0xFFB0B0B0);
		line(g, "Hurts mobs and players up to " + 2 * power + " blocks away", cx, y + 40, 0xFFB0B0B0);
		if (power > 100) {
			line(g, "Huge blasts can freeze the game for a long time", cx, y + 54, INVALID_COLOR);
		} else if (power > 20) {
			line(g, "Big blasts can lag the server", cx, y + 54, 0xFFFFA040);
		}
	}

	//? if >=26.1 {
	private void line(GuiGraphicsExtractor g, String text, int cx, int y, int color) {
		g.centeredText(font, Component.literal(text), cx, y, color);
	//?} else {
	/*private void line(GuiGraphics g, String text, int cx, int y, int color) {
		g.drawCenteredString(font, Component.literal(text), cx, y, color);
	*///?}
	}

	private static double toSlider(int power) {
		return (power - MIN) / (double) (MAX - MIN);
	}

	private static int fromSlider(double v) {
		return (int) Math.round(MIN + v * (MAX - MIN));
	}

	private class PowerSlider extends AbstractSliderButton {
		PowerSlider(int x, int y, int width, int height, int initial) {
			super(x, y, width, height, Component.empty(), toSlider(initial));
			updateMessage();
		}

		/** Moves the knob to a typed power, without touching the box. */
		void show(int p) {
			value = toSlider(p);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal("Blast power: " + fromSlider(value)));
		}

		@Override
		protected void applyValue() {
			power = fromSlider(value);
			syncing = true;
			box.setValue(String.valueOf(power));
			syncing = false;
			box.setTextColor(TEXT_COLOR);
			done.active = true;
		}
	}
}
