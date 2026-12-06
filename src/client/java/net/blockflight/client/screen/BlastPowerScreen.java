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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Sets the blast power (1..50) of the Creative Kamikaze Drone in the player's hand. Opened by right-clicking it. */
public class BlastPowerScreen extends FpvBaseScreen {
	private static final int MAX = KamikazePayload.CREATIVE_MAX_POWER;

	private final InteractionHand hand;
	private int power;

	public BlastPowerScreen(InteractionHand hand, int power) {
		super(Component.literal("Creative Kamikaze Drone"), null);
		this.hand = hand;
		this.power = KamikazePayload.clamp(power, MAX);
	}

	/** For the drone currently in that hand. */
	public static BlastPowerScreen forHand(Player player, InteractionHand hand) {
		return new BlastPowerScreen(hand, CreativeKamikazeDroneItem.blastPower(player.getItemInHand(hand)));
	}

	public int power() {
		return power;
	}

	@Override
	protected void init() {
		int cx = width / 2;
		int y = height / 2 - 20;
		addRenderableWidget(new AbstractSliderButton(cx - 100, y, 200, 20, Component.empty(), (power - 1) / (double) (MAX - 1)) {
			{
				updateMessage();
			}

			@Override
			protected void updateMessage() {
				setMessage(Component.literal("Blast power: " + fromSlider(value)));
			}

			@Override
			protected void applyValue() {
				power = fromSlider(value);
			}
		});
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(cx - 100, y + 74, 98, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			apply();
			onClose();
		}).bounds(cx + 2, y + 74, 98, 20).build());
	}

	private static int fromSlider(double v) {
		return (int) Math.round(1 + v * (MAX - 1));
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
		if (power > 20) {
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
}
