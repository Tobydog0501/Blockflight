package net.blockflight.entity;

import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Legacy (before 0.6.0): a Creative Kamikaze Drone. It loads as a 5" drone with a creative HE warhead of its power. */
public class CreativeKamikazeDroneEntity extends KamikazeDroneEntity {
	public CreativeKamikazeDroneEntity(EntityType<? extends CreativeKamikazeDroneEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected Warhead legacyWarhead(int power) {
		return Warhead.creative(WarheadType.HE, power);
	}

	@Override
	protected int legacyDefaultPower() {
		return Warhead.CREATIVE_DEFAULT_POWER;
	}
}
