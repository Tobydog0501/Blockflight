package net.blockflight.entity;

import net.blockflight.physics.KamikazePayload;
import net.blockflight.registry.ModItems;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * The creative-only kamikaze: its payload always weighs {@link KamikazePayload#CREATIVE_PAYLOAD_GRAMS}, and its blast
 * power is set on the item (right-click it in the air), up to {@link KamikazePayload#CREATIVE_MAX_POWER}.
 */
public class CreativeKamikazeDroneEntity extends KamikazeDroneEntity {
	public CreativeKamikazeDroneEntity(EntityType<? extends CreativeKamikazeDroneEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected Item droneItem() {
		return ModItems.CREATIVE_KAMIKAZE_DRONE;
	}

	@Override
	public int maxPayloadPower() {
		return KamikazePayload.CREATIVE_MAX_POWER;
	}

	@Override
	public int defaultPayloadPower() {
		return KamikazePayload.CREATIVE_DEFAULT_POWER;
	}

	@Override
	public double payloadGrams() {
		return KamikazePayload.CREATIVE_PAYLOAD_GRAMS;
	}
}
