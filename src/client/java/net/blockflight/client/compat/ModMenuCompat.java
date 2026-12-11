package net.blockflight.client.compat;

//? if fabric {
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.blockflight.client.screen.FpvMenuScreen;

/** Mod Menu's Configure button opens the Blockflight menu (the one on K). Only loaded when Mod Menu is installed. */
public final class ModMenuCompat implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return FpvMenuScreen::new;
	}
}
//?}
