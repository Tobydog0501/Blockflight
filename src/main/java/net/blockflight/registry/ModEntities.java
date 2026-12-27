package net.blockflight.registry;

import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroppedWarheadEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final ResourceKey<EntityType<?>> DRONE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id("drone"));
	public static final EntityType<DroneEntity> DRONE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		DRONE_KEY,
		EntityType.Builder.<DroneEntity>of(DroneEntity::new, MobCategory.MISC)
			.sized(DroneEntity.WIDTH, DroneEntity.HEIGHT)
			.clientTrackingRange(16)
			.updateInterval(1)
			//? if >=1.21.11 {
			.build(DRONE_KEY)
			//?} else {
			/*.build(DRONE_KEY.location().toString())
			*///?}
	);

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

	private ModEntities() {
	}

	public static void init() {
	}
}
