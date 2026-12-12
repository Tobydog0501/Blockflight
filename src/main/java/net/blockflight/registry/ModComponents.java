package net.blockflight.registry;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.UUID;
import net.blockflight.physics.KamikazePayload;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Unit;
//? if >=1.20.5 {
import net.blockflight.Blockflight;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
//?} else {
/*import net.blockflight.legacy.ItemComponent;
*///?}
//? if >=1.20.5 && <1.21.11 {
/*import net.minecraft.network.codec.StreamCodec;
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

	/** Marks a Radio linked to a kamikaze drone, so the client knows to fly the real entity (never Freecam). */
	//? if >=1.21.11 {
	public static final DataComponentType<Unit> LINKED_KAMIKAZE = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_kamikaze"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build()
	);
	//?} elif >=1.20.5 {
	/*public static final DataComponentType<Unit> LINKED_KAMIKAZE = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_kamikaze"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build()
	);
	*///?} else {
	/*public static final ItemComponent<Unit> LINKED_KAMIKAZE = new ItemComponent<>("blockflight:linked_kamikaze", Codec.unit(Unit.INSTANCE));
	*///?}

	/**
	 * A kamikaze drone item's payload: its blast power (see {@link KamikazePayload}). 1..10 on a Kamikaze Drone, up to 500
	 * on a Creative Kamikaze Drone; each drone clamps it to its own range. Missing on Kamikaze Drones from before 0.3.4,
	 * which carry {@link KamikazePayload#DEFAULT_POWER}.
	 */
	//? if >=1.20.5 {
	public static final DataComponentType<Integer> KAMIKAZE_PAYLOAD = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("payload"),
		DataComponentType.<Integer>builder()
			.persistent(ExtraCodecs.intRange(KamikazePayload.MIN_POWER, KamikazePayload.CREATIVE_MAX_POWER))
			.networkSynchronized(ByteBufCodecs.VAR_INT)
			.build()
	);
	//?} else {
	/*public static final ItemComponent<Integer> KAMIKAZE_PAYLOAD = new ItemComponent<>("blockflight:payload",
		Codec.intRange(KamikazePayload.MIN_POWER, KamikazePayload.CREATIVE_MAX_POWER));
	*///?}

	/**
	 * Charge (0..1) of the pack in a drone item or of a LiPo Battery item. Missing = full (drones and batteries from
	 * before 0.4.0, and new ones).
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

	private ModComponents() {
	}

	public static void init() {
	}
}
