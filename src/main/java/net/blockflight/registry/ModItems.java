package net.blockflight.registry;

import java.util.function.Function;
//? if >=26.1 {
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
//?} else {
/*import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
*///?}
import net.blockflight.Blockflight;
import net.blockflight.item.BatteryItem;
import net.blockflight.item.CreativeKamikazeDroneItem;
import net.blockflight.item.HandheldJammerItem;
import net.blockflight.item.HintItem;
import net.blockflight.item.DroneItem;
import net.blockflight.item.RadioItem;
import net.blockflight.physics.KamikazePayload;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

public final class ModItems {
	public static final Item DRONE = register("drone", p -> new DroneItem(p, ModEntities.DRONE), new Item.Properties().stacksTo(1));
	public static final Item KAMIKAZE_DRONE = register("kamikaze_drone", p -> new DroneItem(p, ModEntities.KAMIKAZE_DRONE), new Item.Properties().stacksTo(1));
	/** Creative-only (no recipe): fixed 1.2 kg payload, blast power set with a slider. */
	public static final Item CREATIVE_KAMIKAZE_DRONE = register("creative_kamikaze_drone", CreativeKamikazeDroneItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
	public static final Item GOGGLES = register("goggles", Item::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.HEAD));
	public static final Item RADIO = register("radio", RadioItem::new, new Item.Properties().stacksTo(1));
	/** A LiPo pack: swap it into a drone; recharge it by crafting it with redstone dust. */
	public static final Item LIPO_BATTERY = register("lipo_battery", BatteryItem::new, new Item.Properties().stacksTo(1));
	/** Right-click a drone with broken props to fit a new set. */
	public static final Item SPARE_PROPS = register("spare_props", p -> new HintItem(p, "tooltip.blockflight.spare_props"),
		new Item.Properties().stacksTo(16));
	/** Hold right-click to jam drones in front of you. 600 points = 100 s of jamming. */
	public static final Item HANDHELD_JAMMER = register("handheld_jammer", HandheldJammerItem::new,
		new Item.Properties().durability(600).repairable(Items.REDSTONE));
	public static final Item DRONE_JAMMER = register("drone_jammer", p -> new BlockItem(ModBlocks.DRONE_JAMMER, p),
		new Item.Properties().useBlockDescriptionPrefix());

	private ModItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Blockflight.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
	}

	public static void init() {
		//? if >=26.1 {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
		//?} else {
		/*ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
		*///?}
			output.accept(DRONE);
			// One kamikaze per payload size that can be crafted (1..5 TNT).
			for (int tnt = 1; tnt <= KamikazePayload.MAX_TNT; tnt++) {
				ItemStack kamikaze = new ItemStack(KAMIKAZE_DRONE);
				kamikaze.set(ModComponents.KAMIKAZE_PAYLOAD, KamikazePayload.forTnt(tnt));
				output.accept(kamikaze);
			}
			output.accept(CREATIVE_KAMIKAZE_DRONE);
			output.accept(GOGGLES);
			output.accept(RADIO);
			output.accept(LIPO_BATTERY);
			output.accept(SPARE_PROPS);
			output.accept(HANDHELD_JAMMER);
			output.accept(DRONE_JAMMER);
		});
	}
}
