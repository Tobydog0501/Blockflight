package net.blockflight.client.screen;

import java.util.List;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.Rates;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Choose, copy, rename and delete drone profiles. */
public class ProfilesScreen extends FpvBaseScreen {
	private EditBox nameBox;
	private int scroll;

	public ProfilesScreen(@Nullable Screen parent) {
		super(Component.literal("Drone Profiles"), parent);
	}

	@Override
	protected void init() {
		List<DroneProfile> all = ProfileStore.all();
		int x = width / 2 - 160;
		int y = 32;
		int visible = Math.max(1, (height - 120) / 22);
		scroll = (int) clamp(scroll, 0, Math.max(0, all.size() - visible));
		for (int i = scroll; i < all.size() && i < scroll + visible; i++) {
			DroneProfile p = all.get(i);
			boolean active = p == ProfileStore.active();
			addRenderableWidget(Button.builder(Component.literal((active ? "> " : "") + p.name), b -> {
				ProfileStore.select(p.name);
				net.blockflight.client.config.ClientConfig.save();
				rebuildWidgets();
			}).bounds(x, y, 150, 20).build());
			y += 22;
		}

		int rx = x + 160;
		int ry = 32;
		nameBox = addRenderableWidget(new EditBox(font, rx, ry + 100, 160, 20, Component.literal("Name")));
		nameBox.setMaxLength(40);
		nameBox.setValue(ProfileStore.active().name);
		addRenderableWidget(Button.builder(Component.literal("Rename"), b -> {
			ProfileStore.rename(ProfileStore.active(), nameBox.getValue());
			rebuildWidgets();
		}).bounds(rx, ry + 124, 78, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Duplicate"), b -> {
			ProfileStore.duplicate(ProfileStore.active());
			rebuildWidgets();
		}).bounds(rx + 82, ry + 124, 78, 20).build());
		Button del = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> {
			ProfileStore.delete(ProfileStore.active(), true);
			rebuildWidgets();
		}).bounds(rx, ry + 148, 78, 20).build());
		del.active = ProfileStore.all().size() > 1;
		addRenderableWidget(Button.builder(Component.literal("Restore presets"), b -> {
			ProfileStore.restorePresets();
			rebuildWidgets();
		}).bounds(rx + 82, ry + 148, 78, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll -= (int) scrollY;
		rebuildWidgets();
		return true;
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		DroneProfile p = ProfileStore.active();
		int rx = width / 2;
		int y = 34;
		//? if >=26.1 {
		g.text(font, p.name, rx, y, 0xFFFFD060, true);
		//?} else {
		/*g.drawString(font, p.name, rx, y, 0xFFFFD060, true);
		*///?}
		y += 14;
		//? if >=26.1 {
		g.text(font, String.format("%.0f g, %.1f:1 thrust/weight", p.massGrams, p.thrustToWeight()), rx, y, 0xFFB0B0B0, true);
		//?} else {
		/*g.drawString(font, String.format("%.0f g, %.1f:1 thrust/weight", p.massGrams, p.thrustToWeight()), rx, y, 0xFFB0B0B0, true);
		*///?}
		y += 12;
		//? if >=26.1 {
		g.text(font, String.format("%s rates, %.0f deg/s roll", p.rateType.displayName, Rates.maxRate(p.rateType, p.rollRates)), rx, y, 0xFFB0B0B0, true);
		//?} else {
		/*g.drawString(font, String.format("%s rates, %.0f deg/s roll", p.rateType.displayName, Rates.maxRate(p.rateType, p.rollRates)), rx, y, 0xFFB0B0B0, true);
		*///?}
		y += 12;
		//? if >=26.1 {
		g.text(font, String.format("Camera %.0f°, FOV %.0f°", p.cameraAngle, p.fov), rx, y, 0xFFB0B0B0, true);
		//?} else {
		/*g.drawString(font, String.format("Camera %.0f°, FOV %.0f°", p.cameraAngle, p.fov), rx, y, 0xFFB0B0B0, true);
		*///?}
		y += 12;
		//? if >=26.1 {
		g.text(font, p.invincible ? "Invincible" : String.format("Crashes above %.0f m/s", p.crashThreshold), rx, y, 0xFFB0B0B0, true);
		//?} else {
		/*g.drawString(font, p.invincible ? "Invincible" : String.format("Crashes above %.0f m/s", p.crashThreshold), rx, y, 0xFFB0B0B0, true);
		*///?}
	}

	@Override
	public void removed() {
		ProfileStore.saveActive();
	}
}
