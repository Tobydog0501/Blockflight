package net.blockflight.entity;

import net.blockflight.config.ServerConfig;
import net.blockflight.physics.DroneProfile;
import net.blockflight.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A drone carrying an explosive payload. It is always a real entity (never flown as Freecam).
 *
 * <p>Whether the payload is armed lives on the pilot's client, like motor arming. When the payload is armed and the
 * drone hits something nose-first or the pilot presses Detonate, the client asks the server to detonate. An unpiloted
 * kamikaze drone never explodes by itself.
 */
public class KamikazeDroneEntity extends DroneEntity {
	public KamikazeDroneEntity(EntityType<? extends KamikazeDroneEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected Item droneItem() {
		return ModItems.KAMIKAZE_DRONE;
	}

	@Override
	public double payloadGrams() {
		return DroneProfile.KAMIKAZE_PAYLOAD_GRAMS;
	}

	/** Blows up the payload at the given point. Kills are credited to the pilot. */
	public void detonate(ServerLevel level, @Nullable Entity pilot, double x, double y, double z) {
		// Gone first, or the blast would "destroy" this drone and drop it as an item.
		discard();
		ServerConfig cfg = ServerConfig.get();
		if (cfg.kamikazeExplosionPower <= 0) {
			return;
		}
		level.explode(this, level.damageSources().explosion(this, pilot), null, x, y, z, cfg.kamikazeExplosionPower, false,
			cfg.kamikazeBreaksBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}
}
