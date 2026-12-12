package net.blockflight.registry;

import java.util.function.Consumer;
import java.util.function.Function;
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
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
//? if <1.21.11 {
/*import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.level.Level;
*///?}
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

public final class ModItems {
	public static final Item DRONE = register("drone", p -> new DroneItem(p, () -> ModEntities.DRONE), new Item.Properties().stacksTo(1));
	public static final Item KAMIKAZE_DRONE = register("kamikaze_drone", p -> new DroneItem(p, () -> ModEntities.KAMIKAZE_DRONE), new Item.Properties().stacksTo(1));
	/** Creative-only (no recipe): fixed 1.2 kg payload, blast power set with a slider. */
	public static final Item CREATIVE_KAMIKAZE_DRONE = register("creative_kamikaze_drone", CreativeKamikazeDroneItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
	//? if >=1.21.11 {
	public static final Item GOGGLES = register("goggles", Item::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.HEAD));
	//?} else {
	/*public static final Item GOGGLES = register("goggles", GogglesItem::new, new Item.Properties().stacksTo(1));
	*///?}
	public static final Item RADIO = register("radio", RadioItem::new, new Item.Properties().stacksTo(1));
	/** A LiPo pack: swap it into a drone; recharge it by crafting it with redstone dust. */
	public static final Item LIPO_BATTERY = register("lipo_battery", BatteryItem::new, new Item.Properties().stacksTo(1));
	/** Right-click a drone with broken props to fit a new set. */
	public static final Item SPARE_PROPS = register("spare_props", p -> new HintItem(p, "tooltip.blockflight.spare_props"),
		new Item.Properties().stacksTo(16));
	/** Hold right-click to jam drones in front of you. 600 points = 100 s of jamming. */
	public static final Item HANDHELD_JAMMER = register("handheld_jammer", HandheldJammerItem::new,
		//? if >=1.21.11 {
		new Item.Properties().durability(600).repairable(Items.REDSTONE));
		//?} else {
		/*new Item.Properties().durability(600));
		*///?}
	public static final Item DRONE_JAMMER = register("drone_jammer", p -> new BlockItem(ModBlocks.DRONE_JAMMER, p),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}

	private ModItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Blockflight.id(name));
		//? if >=1.21.11 {
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
		//?} else {
		/*return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props));
		*///?}
	}

	//? if <1.21.11 {
	/*// Worn on the head and put on with a right-click, like the newer versions' equippable component.
	private static final class GogglesItem extends Item implements Equipable {
		GogglesItem(Item.Properties properties) {
			super(properties);
		}

		@Override
		public EquipmentSlot getEquipmentSlot() {
			return EquipmentSlot.HEAD;
		}

		@Override
		public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
			return swapWithEquipmentSlot(this, level, player, hand);
		}
	}
	*///?}

	/** Registers the items (by loading this class). */
	public static void init() {
	}

	/** The mod's items, in the Tools & Utilities creative tab ({@link #CREATIVE_TAB}). */
	public static void creativeTabItems(Consumer<ItemStack> output) {
		output.accept(new ItemStack(DRONE));
		// One kamikaze per payload size that can be crafted (1..5 TNT).
		for (int tnt = 1; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			ItemStack kamikaze = new ItemStack(KAMIKAZE_DRONE);
			ItemData.set(kamikaze, ModComponents.KAMIKAZE_PAYLOAD, KamikazePayload.forTnt(tnt));
			output.accept(kamikaze);
		}
		output.accept(new ItemStack(CREATIVE_KAMIKAZE_DRONE));
		output.accept(new ItemStack(GOGGLES));
		output.accept(new ItemStack(RADIO));
		output.accept(new ItemStack(LIPO_BATTERY));
		output.accept(new ItemStack(SPARE_PROPS));
		output.accept(new ItemStack(HANDHELD_JAMMER));
		output.accept(new ItemStack(DRONE_JAMMER));
	}

	public static final ResourceKey<CreativeModeTab> CREATIVE_TAB = CreativeModeTabs.TOOLS_AND_UTILITIES;
}
