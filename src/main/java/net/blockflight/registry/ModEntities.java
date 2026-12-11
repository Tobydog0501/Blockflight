package net.blockflight.registry;

import net.blockflight.Blockflight;
import net.blockflight.entity.CreativeKamikazeDroneEntity;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.KamikazeDroneEntity;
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

	public static final ResourceKey<EntityType<?>> KAMIKAZE_DRONE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id("kamikaze_drone"));
	public static final EntityType<KamikazeDroneEntity> KAMIKAZE_DRONE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		KAMIKAZE_DRONE_KEY,
		EntityType.Builder.<KamikazeDroneEntity>of(KamikazeDroneEntity::new, MobCategory.MISC)
			.sized(DroneEntity.WIDTH, DroneEntity.HEIGHT)
			.clientTrackingRange(16)
			.updateInterval(1)
			//? if >=1.21.11 {
			.build(KAMIKAZE_DRONE_KEY)
			//?} else {
			/*.build(KAMIKAZE_DRONE_KEY.location().toString())
			*///?}
	);

	public static final ResourceKey<EntityType<?>> CREATIVE_KAMIKAZE_DRONE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Blockflight.id("creative_kamikaze_drone"));
	public static final EntityType<CreativeKamikazeDroneEntity> CREATIVE_KAMIKAZE_DRONE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CREATIVE_KAMIKAZE_DRONE_KEY,
		EntityType.Builder.<CreativeKamikazeDroneEntity>of(CreativeKamikazeDroneEntity::new, MobCategory.MISC)
			.sized(DroneEntity.WIDTH, DroneEntity.HEIGHT)
			.clientTrackingRange(16)
			.updateInterval(1)
			//? if >=1.21.11 {
			.build(CREATIVE_KAMIKAZE_DRONE_KEY)
			//?} else {
			/*.build(CREATIVE_KAMIKAZE_DRONE_KEY.location().toString())
			*///?}
	);

	private ModEntities() {
	}

	public static void init() {
	}
}
