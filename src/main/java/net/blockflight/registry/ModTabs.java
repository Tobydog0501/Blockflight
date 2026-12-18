package net.blockflight.registry;

import net.blockflight.Blockflight;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
//? if fabric && >=26.1 {
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
//?} elif fabric {
/*import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
*///?}

/** The mod's own creative tab, "Blockflight", with every item in it. */
public final class ModTabs {
	public static final ResourceKey<CreativeModeTab> MAIN_KEY = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Blockflight.id("main"));
	public static final CreativeModeTab MAIN = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MAIN_KEY, builder()
		.title(Component.translatable("itemGroup.blockflight.main"))
		.icon(() -> new ItemStack(ModItems.DRONE))
		.displayItems((params, output) -> ModItems.creativeTabItems(output::accept))
		.build());

	private ModTabs() {
	}

	private static CreativeModeTab.Builder builder() {
		//? if fabric && >=26.1 {
		return FabricCreativeModeTab.builder();
		//?} elif fabric {
		/*return FabricItemGroup.builder();
		*///?} else {
		/*return CreativeModeTab.builder();
		*///?}
	}

	/** Registers the tab (by loading this class). */
	public static void init() {
	}
}
