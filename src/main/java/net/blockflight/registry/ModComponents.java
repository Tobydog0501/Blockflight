package net.blockflight.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.blockflight.payload.DummyPayload;
import net.blockflight.payload.Loadout;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Unit;
//? if >=1.20.5 {
import io.netty.buffer.ByteBuf;
import net.blockflight.Blockflight;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
//?} else {
/*import net.blockflight.legacy.ItemComponent;
*///?}

/** The mod's item data, read and written through {@link ItemData}. Kept in the item's NBT before 1.20.5. */
public final class ModComponents {
	/** The drone a Radio item is linked to. */
	//? if >=1.20.5 {
	public static final DataComponentType<UUID> LINKED_DRONE = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_drone"),
		DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build()
	);
	//?} else {
	/*public static final ItemComponent<UUID> LINKED_DRONE = new ItemComponent<>("blockflight:linked_drone", UUIDUtil.CODEC);
	*///?}

	/**
	 * Marks a Radio linked to a drone that carries a payload (a warhead or a dropper), for its tooltip. The id is from 0.3.0,
	 * when only kamikaze drones had payloads.
	 */
	//? if >=1.21.11 {
	public static final DataComponentType<Unit> LINKED_ARMED = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_kamikaze"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build()
	);
	//?} elif >=1.20.5 {
	/*public static final DataComponentType<Unit> LINKED_ARMED = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_kamikaze"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build()
	);
	*///?} else {
	/*public static final ItemComponent<Unit> LINKED_ARMED = new ItemComponent<>("blockflight:linked_kamikaze", Codec.unit(Unit.INSTANCE));
	*///?}

	/** How much TNT a warhead item was crafted with (1..8). Missing = 1. */
	//? if >=1.20.5 {
	public static final DataComponentType<Integer> TNT = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("tnt"),
		DataComponentType.<Integer>builder()
			.persistent(ExtraCodecs.intRange(Warhead.MIN_TNT, Warhead.MAX_TNT))
			.networkSynchronized(ByteBufCodecs.VAR_INT)
			.build()
	);
	//?} else {
	/*public static final ItemComponent<Integer> TNT = new ItemComponent<>("blockflight:tnt", Codec.intRange(Warhead.MIN_TNT, Warhead.MAX_TNT));
	*///?}

	public static final Codec<Warhead> WARHEAD_CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(WarheadType::byId, t -> t.id).fieldOf("type").forGetter(Warhead::type),
		Codec.INT.optionalFieldOf("tnt", Warhead.MIN_TNT).forGetter(Warhead::tnt),
		Codec.INT.optionalFieldOf("power", 0).forGetter(Warhead::creativePower)
	).apply(i, Warhead::new));

	//? if >=1.20.5 {
	public static final StreamCodec<ByteBuf, Warhead> WARHEAD_STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, w -> w.type().ordinal(),
		ByteBufCodecs.VAR_INT, Warhead::tnt,
		ByteBufCodecs.VAR_INT, Warhead::creativePower,
		(type, tnt, power) -> new Warhead(WarheadType.byOrdinal(type), tnt, power)
	);
	//?}

	/** The warhead mounted on a drone item, or the setting of a Creative Warhead item. */
	//? if >=1.20.5 {
	public static final DataComponentType<Warhead> WARHEAD = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("warhead"),
		DataComponentType.<Warhead>builder().persistent(WARHEAD_CODEC).networkSynchronized(WARHEAD_STREAM_CODEC).build()
	);
	//?} else {
	/*public static final ItemComponent<Warhead> WARHEAD = new ItemComponent<>("blockflight:warhead", WARHEAD_CODEC);
	*///?}

	/** A drone item's payload dropper and the warheads in it (present = it has a dropper, maybe empty). */
	//? if >=1.20.5 {
	public static final DataComponentType<List<Warhead>> DROPPER = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("dropper"),
		DataComponentType.<List<Warhead>>builder()
			.persistent(WARHEAD_CODEC.listOf())
			.networkSynchronized(WARHEAD_STREAM_CODEC.apply(ByteBufCodecs.list(Loadout.MAX_BOMBS)))
			.build()
	);
	//?} else {
	/*public static final ItemComponent<List<Warhead>> DROPPER = new ItemComponent<>("blockflight:dropper", WARHEAD_CODEC.listOf());
	*///?}

	/** On a drone item: there's a Scout Component in the warhead's place. */
	//? if >=1.21.11 {
	public static final DataComponentType<Unit> SCOUT = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("scout_component"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build()
	);
	//?} elif >=1.20.5 {
	/*public static final DataComponentType<Unit> SCOUT = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("scout_component"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build()
	);
	*///?} else {
	/*public static final ItemComponent<Unit> SCOUT = new ItemComponent<>("blockflight:scout_component", Codec.unit(Unit.INSTANCE));
	*///?}

	/** How much sand a Dummy Payload was crafted with (1..8, missing = 1), or the one on a drone item. */
	//? if >=1.20.5 {
	public static final DataComponentType<Integer> DUMMY = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("dummy_payload"),
		DataComponentType.<Integer>builder()
			.persistent(ExtraCodecs.intRange(DummyPayload.MIN_SAND, DummyPayload.MAX_SAND))
			.networkSynchronized(ByteBufCodecs.VAR_INT)
			.build()
	);
	//?} else {
	/*public static final ItemComponent<Integer> DUMMY = new ItemComponent<>("blockflight:dummy_payload", Codec.intRange(DummyPayload.MIN_SAND, DummyPayload.MAX_SAND));
	*///?}

	/**
	 * Charge (0..1) of a LiPo Battery item (missing = full), or of the pack in a drone item. On a drone item it also
	 * says the drone has a pack at all: a drone item without it has none (a new drone).
	 */
	//? if >=1.20.5 {
	public static final DataComponentType<Float> BATTERY_CHARGE = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("battery_charge"),
		DataComponentType.<Float>builder().persistent(Codec.floatRange(0, 1)).networkSynchronized(ByteBufCodecs.FLOAT).build()
	);
	//?} else {
	/*public static final ItemComponent<Float> BATTERY_CHARGE = new ItemComponent<>("blockflight:battery_charge", Codec.floatRange(0, 1));
	*///?}

	/** Health (0..1) of a drone item's four props, front left, front right, rear left, rear right. Missing = intact. */
	//? if >=1.20.5 {
	public static final DataComponentType<List<Float>> PROP_HEALTH = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("prop_health"),
		DataComponentType.<List<Float>>builder()
			.persistent(Codec.floatRange(0, 1).listOf())
			.networkSynchronized(ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(4)))
			.build()
	);
	//?} else {
	/*public static final ItemComponent<List<Float>> PROP_HEALTH = new ItemComponent<>("blockflight:prop_health", Codec.floatRange(0, 1).listOf());
	*///?}

	/** The VTX part fitted to a drone item ({@link net.blockflight.physics.Vtx#id}). Missing = the one its frame came with. */
	//? if >=1.20.5 {
	public static final DataComponentType<String> VTX = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("vtx"),
		DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build()
	);
	//?} else {
	/*public static final ItemComponent<String> VTX = new ItemComponent<>("blockflight:vtx", Codec.STRING);
	*///?}

	/** How much fiber (0..1) is left on a Fiber Spool item, or on the spool of a drone item. Missing = a new one. */
	//? if >=1.20.5 {
	public static final DataComponentType<Float> FIBER_LEFT = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("fiber_left"),
		DataComponentType.<Float>builder().persistent(Codec.floatRange(0, 1)).networkSynchronized(ByteBufCodecs.FLOAT).build()
	);
	//?} else {
	/*public static final ItemComponent<Float> FIBER_LEFT = new ItemComponent<>("blockflight:fiber_left", Codec.floatRange(0, 1));
	*///?}

	/** The Drone Radar a Portable Radar Map, Radar Screen, Drone Alarm or Drone Interceptor item is linked to. */
	//? if >=1.20.5 {
	public static final DataComponentType<GlobalPos> LINKED_RADAR = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_radar"),
		DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build()
	);
	//?} else {
	/*public static final ItemComponent<GlobalPos> LINKED_RADAR = new ItemComponent<>("blockflight:linked_radar", GlobalPos.CODEC);
	*///?}

	/** The Antenna Mast a Radio is linked to: the goggles' second antenna. */
	//? if >=1.20.5 {
	public static final DataComponentType<GlobalPos> LINKED_ANTENNA = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_antenna"),
		DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build()
	);
	//?} else {
	/*public static final ItemComponent<GlobalPos> LINKED_ANTENNA = new ItemComponent<>("blockflight:linked_antenna", GlobalPos.CODEC);
	*///?}

	/** Whose drone pilot the villager is that holds this Radio ({@link net.blockflight.npc.VillagerPilots}). */
	//? if >=1.20.5 {
	public static final DataComponentType<UUID> RADIO_OWNER = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("radio_owner"),
		DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build()
	);
	//?} else {
	/*public static final ItemComponent<UUID> RADIO_OWNER = new ItemComponent<>("blockflight:radio_owner", UUIDUtil.CODEC);
	*///?}

	/** On such a Radio: he doesn't scout by himself, he only sends drones to where his player points. */
	//? if >=1.21.11 {
	public static final DataComponentType<Unit> SCOUTING_OFF = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("scouting_off"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build()
	);
	//?} elif >=1.20.5 {
	/*public static final DataComponentType<Unit> SCOUTING_OFF = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("scouting_off"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build()
	);
	*///?} else {
	/*public static final ItemComponent<Unit> SCOUTING_OFF = new ItemComponent<>("blockflight:scouting_off", Codec.unit(Unit.INSTANCE));
	*///?}

	//? if >=1.20.5 {
	/** A name that servers up to 0.9.6 still have ({@link ModEntities#OLD_NAMES}). Nothing reads it. */
	public static final DataComponentType<Integer> OLD_PAYLOAD = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("payload"),
		DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build()
	);
	//?}

	private ModComponents() {
	}

	public static void init() {
	}
}
