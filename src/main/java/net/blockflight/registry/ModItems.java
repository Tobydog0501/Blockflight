package net.blockflight.registry;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.blockflight.Blockflight;
import net.blockflight.item.BatteryItem;
import net.blockflight.item.CreativeWarheadItem;
import net.blockflight.item.DirectionFinderItem;
import net.blockflight.item.DroneCrewItem;
import net.blockflight.item.DummyPayloadItem;
import net.blockflight.item.FiberSpoolItem;
import net.blockflight.item.HandheldJammerItem;
import net.blockflight.item.HandheldRadarItem;
import net.blockflight.item.HintBlockItem;
import net.blockflight.item.HintItem;
import net.blockflight.item.DroneItem;
import net.blockflight.item.DroneNetItem;
import net.blockflight.item.RadarLinkedBlockItem;
import net.blockflight.item.RadarMapItem;
import net.blockflight.item.RadioItem;
import net.blockflight.item.WarheadItem;
import net.blockflight.payload.DummyPayload;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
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
	// Drones, one per frame size. The 5" keeps the id "drone" from before 0.6.0, so drones in old worlds stay.
	public static final Item DRONE_3IN = register("drone_3in", p -> new DroneItem(p, Frame.THREE), new Item.Properties().stacksTo(1));
	public static final Item DRONE = register("drone", p -> new DroneItem(p, Frame.FIVE), new Item.Properties().stacksTo(1));
	public static final Item DRONE_7IN = register("drone_7in", p -> new DroneItem(p, Frame.SEVEN), new Item.Properties().stacksTo(1));
	public static final Item DRONE_10IN = register("drone_10in", p -> new DroneItem(p, Frame.TEN), new Item.Properties().stacksTo(1));
	/** Names that servers up to 0.9.6 still have ({@link ModEntities#OLD_NAMES}): 5" drones, and not in the creative tab. */
	public static final List<Item> OLD_NAMES = List.of(
		register("kamikaze_drone", p -> new DroneItem(p, Frame.FIVE), new Item.Properties().stacksTo(1)),
		register("creative_kamikaze_drone", p -> new DroneItem(p, Frame.FIVE), new Item.Properties().stacksTo(1)));
	//? if >=1.21.11 {
	public static final Item GOGGLES = register("goggles", Item::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.HEAD));
	//?} else {
	/*public static final Item GOGGLES = register("goggles", GogglesItem::new, new Item.Properties().stacksTo(1));
	*///?}
	public static final Item RADIO = register("radio", RadioItem::new, new Item.Properties().stacksTo(1));
	// LiPo packs, one per frame size; only the matching one fits. The 5" pack keeps the id "lipo_battery".
	public static final Item LIPO_BATTERY_3IN = register("lipo_battery_3in", p -> new BatteryItem(p, Frame.THREE), new Item.Properties().stacksTo(1));
	public static final Item LIPO_BATTERY = register("lipo_battery", p -> new BatteryItem(p, Frame.FIVE), new Item.Properties().stacksTo(1));
	public static final Item LIPO_BATTERY_7IN = register("lipo_battery_7in", p -> new BatteryItem(p, Frame.SEVEN), new Item.Properties().stacksTo(1));
	public static final Item LIPO_BATTERY_10IN = register("lipo_battery_10in", p -> new BatteryItem(p, Frame.TEN), new Item.Properties().stacksTo(1));
	/** Right-click a drone with broken props to fit a new set (any frame size). */
	public static final Item SPARE_PROPS = register("spare_props", p -> new HintItem(p, "tooltip.blockflight.spare_props"),
		new Item.Properties().stacksTo(16));
	public static final Item HE_WARHEAD = register("he_warhead", p -> new WarheadItem(p, WarheadType.HE), new Item.Properties().stacksTo(8));
	public static final Item THERMAL_WARHEAD = register("thermal_warhead", p -> new WarheadItem(p, WarheadType.THERMAL), new Item.Properties().stacksTo(8));
	public static final Item AP_WARHEAD = register("ap_warhead", p -> new WarheadItem(p, WarheadType.AP), new Item.Properties().stacksTo(8));
	/** Creative-only (no recipe): any type, blast power 1..500 set with a screen, a fixed 1.2 kg. */
	public static final Item CREATIVE_WARHEAD = register("creative_warhead", CreativeWarheadItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
	/** Fits on a 5", 7" or 10" drone; holds up to 5 warheads, released with the Drop key. */
	public static final Item PAYLOAD_DROPPER = register("payload_dropper", p -> new HintItem(p, "tooltip.blockflight.payload_dropper"),
		new Item.Properties().stacksTo(1));
	/** Goes in the warhead's place on any drone: what its pilot sees gets marked for their team. */
	public static final Item SCOUT_COMPONENT = register("scout_component", p -> new HintItem(p, "tooltip.blockflight.scout_component"),
		new Item.Properties().stacksTo(16));
	/** As heavy as a warhead, to practise with. */
	public static final Item DUMMY_PAYLOAD = register("dummy_payload", DummyPayloadItem::new, new Item.Properties().stacksTo(8));
	/** Video transmitter upgrades: right-click a drone to fit one that's better than the VTX its frame came with. */
	public static final Item VTX_1W = register("vtx_1w", p -> new HintItem(p, "tooltip.blockflight.vtx_1w"), new Item.Properties().stacksTo(16));
	public static final Item VTX_1G3 = register("vtx_1g3", p -> new HintItem(p, "tooltip.blockflight.vtx_1g3"), new Item.Properties().stacksTo(16));
	/** Takes the place of the video transmitter: the pilot's link is a fiber, as long as there's some left. */
	public static final Item FIBER_SPOOL = register("fiber_spool", FiberSpoolItem::new, new Item.Properties().stacksTo(16));
	/** A second antenna for the goggles: right-click it with the radio. */
	public static final Item ANTENNA_MAST = register("antenna_mast", p -> new HintBlockItem(ModBlocks.ANTENNA_MAST, p, "tooltip.blockflight.antenna_mast"),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}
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
	public static final Item DRONE_RADAR = register("drone_radar", p -> new BlockItem(ModBlocks.DRONE_RADAR, p),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}
	/** Linked to a radar by right-clicking it, it shows the radar's scope while held. */
	public static final Item RADAR_MAP = register("radar_map", RadarMapItem::new, new Item.Properties().stacksTo(1));
	public static final Item RADAR_SCREEN = register("radar_screen", p -> new RadarLinkedBlockItem(ModBlocks.RADAR_SCREEN, p, "tooltip.blockflight.radar_screen"),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}
	public static final Item DRONE_ALARM = register("drone_alarm", p -> new RadarLinkedBlockItem(ModBlocks.DRONE_ALARM, p, "tooltip.blockflight.drone_alarm"),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}

	public static final Item DRONE_INTERCEPTOR = register("drone_interceptor",
		p -> new RadarLinkedBlockItem(ModBlocks.DRONE_INTERCEPTOR, p, "tooltip.blockflight.drone_interceptor"),
		//? if >=1.21.11 {
		new Item.Properties().useBlockDescriptionPrefix());
		//?} else {
		/*new Item.Properties());
		*///?}
	/** Right-click a Drone Interceptor to load it. */
	public static final Item INTERCEPTOR_MISSILE = register("interceptor_missile", p -> new HintItem(p, "tooltip.blockflight.interceptor_missile"),
		new Item.Properties().stacksTo(8));

	/** Beeps faster and higher the better it points at a pilot's radio. */
	public static final Item DIRECTION_FINDER = register("direction_finder", DirectionFinderItem::new, new Item.Properties().stacksTo(1));

	/** Shows drones and marked enemies around whoever holds it, in either hand. */
	public static final Item HANDHELD_RADAR = register("handheld_radar", HandheldRadarItem::new, new Item.Properties().stacksTo(1));

	/** Creative-only (no recipe): puts an enemy drone crew down. */
	public static final Item DRONE_CREW = register("drone_crew", DroneCrewItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

	public static final Item DRONE_NET = register("drone_net", p -> new DroneNetItem(ModBlocks.DRONE_NET, p, "tooltip.blockflight.drone_net"),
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

	public static Item drone(Frame frame) {
		return switch (frame) {
			case THREE -> DRONE_3IN;
			case FIVE -> DRONE;
			case SEVEN -> DRONE_7IN;
			case TEN -> DRONE_10IN;
		};
	}

	public static Item battery(Frame frame) {
		return switch (frame) {
			case THREE -> LIPO_BATTERY_3IN;
			case FIVE -> LIPO_BATTERY;
			case SEVEN -> LIPO_BATTERY_7IN;
			case TEN -> LIPO_BATTERY_10IN;
		};
	}

	public static Item warhead(WarheadType type) {
		return switch (type) {
			case HE -> HE_WARHEAD;
			case THERMAL -> THERMAL_WARHEAD;
			case AP -> AP_WARHEAD;
		};
	}

	/** The VTX part item, or null for the ones that only come built into a frame. */
	public static @org.jspecify.annotations.Nullable Item vtx(Vtx vtx) {
		return switch (vtx) {
			case W1 -> VTX_1W;
			case GHZ1_3 -> VTX_1G3;
			case FIBER -> FIBER_SPOOL;
			default -> null;
		};
	}

	/** The VTX a part item is, or null if it isn't one. */
	public static @org.jspecify.annotations.Nullable Vtx vtxOf(ItemStack stack) {
		if (stack.is(VTX_1W)) return Vtx.W1;
		if (stack.is(VTX_1G3)) return Vtx.GHZ1_3;
		if (stack.is(FIBER_SPOOL)) return Vtx.FIBER;
		return null;
	}

	/** The items drawn as a 3D model in the hand (all but the blocks, which have block models). */
	public static Item[] withModels() {
		return new Item[] {DRONE_3IN, DRONE, DRONE_7IN, DRONE_10IN, GOGGLES, RADIO, LIPO_BATTERY_3IN, LIPO_BATTERY,
			LIPO_BATTERY_7IN, LIPO_BATTERY_10IN, SPARE_PROPS, HE_WARHEAD, THERMAL_WARHEAD, AP_WARHEAD, CREATIVE_WARHEAD, PAYLOAD_DROPPER, SCOUT_COMPONENT, DUMMY_PAYLOAD,
			VTX_1W, VTX_1G3, FIBER_SPOOL, HANDHELD_JAMMER, DIRECTION_FINDER, HANDHELD_RADAR, DRONE_CREW, RADAR_MAP, INTERCEPTOR_MISSILE, OLD_NAMES.get(0), OLD_NAMES.get(1)};
	}

	/** The mod's items, in its own creative tab ({@link ModTabs}). */
	public static void creativeTabItems(Consumer<ItemStack> output) {
		for (Frame f : Frame.values()) {
			output.accept(new ItemStack(drone(f)));
		}
		for (Frame f : Frame.values()) {
			output.accept(new ItemStack(battery(f)));
		}
		output.accept(new ItemStack(SPARE_PROPS));
		output.accept(new ItemStack(PAYLOAD_DROPPER));
		output.accept(new ItemStack(SCOUT_COMPONENT));
		output.accept(new ItemStack(VTX_1W));
		output.accept(new ItemStack(VTX_1G3));
		output.accept(new ItemStack(FIBER_SPOOL));
		// Every warhead that can be crafted: each type with 1..8 TNT.
		for (WarheadType type : WarheadType.values()) {
			for (int tnt = Warhead.MIN_TNT; tnt <= Warhead.MAX_TNT; tnt++) {
				output.accept(WarheadItem.stack(Warhead.of(type, tnt)));
			}
		}
		output.accept(new ItemStack(CREATIVE_WARHEAD));
		for (int sand = DummyPayload.MIN_SAND; sand <= DummyPayload.MAX_SAND; sand++) {
			output.accept(DummyPayloadItem.stack(sand));
		}
		output.accept(new ItemStack(GOGGLES));
		output.accept(new ItemStack(RADIO));
		output.accept(new ItemStack(ANTENNA_MAST));
		output.accept(new ItemStack(DIRECTION_FINDER));
		output.accept(new ItemStack(HANDHELD_JAMMER));
		output.accept(new ItemStack(DRONE_JAMMER));
		output.accept(new ItemStack(DRONE_RADAR));
		output.accept(new ItemStack(RADAR_MAP));
		output.accept(new ItemStack(HANDHELD_RADAR));
		output.accept(new ItemStack(RADAR_SCREEN));
		output.accept(new ItemStack(DRONE_ALARM));
		output.accept(new ItemStack(DRONE_INTERCEPTOR));
		output.accept(new ItemStack(INTERCEPTOR_MISSILE));
		output.accept(new ItemStack(DRONE_NET));
		output.accept(new ItemStack(DRONE_CREW));
	}
}
