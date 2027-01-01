package net.blockflight.registry;

import java.util.List;
import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroppedWarheadEntity;
import net.blockflight.entity.FiberEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final EntityType<DroneEntity> DRONE = drone("drone");
	/**
	 * Names from before 0.6.0, when a kamikaze was a drone of its own. Servers up to 0.9.6 have them, and mod loaders only let a player in whose game knows every name
	 * that the server has: without these, nobody could update before their server does. There's nothing special about them any more, they're drones like any other.
	 * The same: {@link ModItems#OLD_NAMES}, {@code ModComponents.OLD_PAYLOAD}.
	 */
	public static final List<EntityType<DroneEntity>> OLD_NAMES = List.of(drone("kamikaze_drone"), drone("creative_kamikaze_drone"));

	/** A warhead falling from a payload dropper. */
	public static final ResourceKey<EntityType<?>> DROPPED_WARHEAD_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id("dropped_warhead"));
	public static final EntityType<DroppedWarheadEntity> DROPPED_WARHEAD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		DROPPED_WARHEAD_KEY,
		EntityType.Builder.<DroppedWarheadEntity>of(DroppedWarheadEntity::new, MobCategory.MISC)
			.sized(0.3F, 0.3F)
			.clientTrackingRange(8)
			.updateInterval(5)
			//? if >=1.21.11 {
			.build(DROPPED_WARHEAD_KEY)
			//?} else {
			/*.build(DROPPED_WARHEAD_KEY.location().toString())
			*///?}
	);

	/** A piece of the fiber behind a drone. Where it is goes with its data, not with its position. */
	public static final ResourceKey<EntityType<?>> FIBER_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id("fiber"));
	public static final EntityType<FiberEntity> FIBER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		FIBER_KEY,
		EntityType.Builder.<FiberEntity>of(FiberEntity::new, MobCategory.MISC)
			.sized(0.2F, 0.1F)
			.clientTrackingRange(4)
			.updateInterval(Integer.MAX_VALUE)
			.fireImmune()
			.noSave()
			.noSummon()
			//? if >=1.21.11 {
			.build(FIBER_KEY)
			//?} else {
			/*.build(FIBER_KEY.location().toString())
			*///?}
	);

	private static EntityType<DroneEntity> drone(String name) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<DroneEntity>of(DroneEntity::new, MobCategory.MISC)
			.sized(DroneEntity.WIDTH, DroneEntity.HEIGHT)
			.clientTrackingRange(32) // as far as players: whoever watches its video needs it, too
			.updateInterval(1)
			//? if >=1.21.11 {
			.build(key));
			//?} else {
			/*.build(key.location().toString()));
			*///?}
	}

	private ModEntities() {
	}

	public static void init() {
	}
}
