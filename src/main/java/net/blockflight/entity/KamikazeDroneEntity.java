package net.blockflight.entity;

import java.util.UUID;
import net.blockflight.config.ServerConfig;
import net.blockflight.physics.DroneProfile;
import net.blockflight.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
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
 *
 * <p>The client also tells the server when the payload is armed or made safe, so a drone that is shot down (or
 * blown up, or hit) with its payload armed goes off where it is instead of dropping as an item.
 */
public class KamikazeDroneEntity extends DroneEntity {
	/** Server side: the pilot has the payload armed. Not saved; every new flight starts safe. */
	private boolean payloadArmed;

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

	@Override
	public void setPilot(@Nullable UUID pilot) {
		super.setPilot(pilot);
		// A new flight starts safe, and taking the goggles off makes the payload safe (same as on the client).
		payloadArmed = false;
	}

	public boolean isPayloadArmed() {
		return payloadArmed;
	}

	public void setPayloadArmed(boolean armed) {
		payloadArmed = armed && getPilot() != null;
	}

	/** Armed: the hit sets the payload off, credited to whoever hit it (else the pilot). Safe: breaks like any drone. */
	@Override
	protected String destroy(ServerLevel level, DamageSource source, boolean shot) {
		if (!payloadArmed) {
			return super.destroy(level, source, shot);
		}
		Entity culprit = source.getEntity();
		if (culprit == null && getPilot() != null) {
			culprit = level.getServer().getPlayerList().getPlayer(getPilot());
		}
		detonate(level, culprit, getX(), getY() + CENTER_OFFSET, getZ());
		return shot ? "message.blockflight.shot_down_detonated" : "message.blockflight.drone_destroyed_detonated";
	}

	/** Blows up the payload at the given point. Kills are credited to {@code culprit} (normally the pilot). */
	public void detonate(ServerLevel level, @Nullable Entity culprit, double x, double y, double z) {
		// Gone first, or the blast would "destroy" this drone and drop it as an item.
		discard();
		ServerConfig cfg = ServerConfig.get();
		if (cfg.kamikazeExplosionPower <= 0) {
			return;
		}
		level.explode(this, level.damageSources().explosion(this, culprit), null, x, y, z, cfg.kamikazeExplosionPower, false,
			cfg.kamikazeBreaksBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}
}
