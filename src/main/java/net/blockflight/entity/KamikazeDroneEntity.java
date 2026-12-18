package net.blockflight.entity;

import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
//? if >=1.21.2 {
import net.minecraft.world.level.storage.ValueInput;
//?} else {
/*import net.minecraft.nbt.CompoundTag;
*///?}

/**
 * Legacy (before 0.6.0): a Kamikaze Drone saved in an old world. It loads as a 5" drone with a pack and an HE warhead
 * of its old size (2 blast power per TNT), and from then on is an ordinary {@link DroneEntity}; picked up, it becomes a
 * 5" drone item.
 */
public class KamikazeDroneEntity extends DroneEntity {
	public KamikazeDroneEntity(EntityType<? extends KamikazeDroneEntity> type, Level level) {
		super(type, level);
	}

	/** The warhead for an old save's blast power (missing = the default from before 0.3.4). */
	protected Warhead legacyWarhead(int power) {
		return Warhead.of(WarheadType.HE, power / Warhead.POWER_PER_TNT);
	}

	protected int legacyDefaultPower() {
		return 6;
	}

	//? if >=1.21.2 {
	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (warhead() == null && dropperLoad() == null) {
			setWarhead(legacyWarhead(input.getIntOr("payload_power", legacyDefaultPower())));
		}
	}
	//?} else {
	/*@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (warhead() == null && dropperLoad() == null) {
			setWarhead(legacyWarhead(tag.contains("payload_power") ? tag.getInt("payload_power") : legacyDefaultPower()));
		}
	}
	*///?}
}
