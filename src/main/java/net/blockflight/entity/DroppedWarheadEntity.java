package net.blockflight.entity;

import net.blockflight.item.WarheadItem;
import net.blockflight.payload.Warhead;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.server.WarheadEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A warhead released from a drone's payload dropper. It falls like any thrown item (gravity 0.03 and drag 0.99 per
 * tick, which the OSD's impact marker simulates) and goes off by its type when it hits a block or an entity. It is the
 * warhead item in flight (drawn as one), and the item says what warhead it is. Its owner, credited with the kills, is
 * the pilot.
 */
public class DroppedWarheadEntity extends ThrowableItemProjectile {
	/** How far under the drone's center it starts, clear of the frame. */
	public static final double DROP_OFFSET = 0.25;
	/** The drone that dropped it: it can't hit it. Not saved. */
	private int sourceDrone = -1;

	public DroppedWarheadEntity(EntityType<? extends DroppedWarheadEntity> type, Level level) {
		super(type, level);
	}

	/** A live warhead under the drone, moving with it, or null if the type isn't registered (can't happen). */
	public static @Nullable DroppedWarheadEntity create(ServerLevel level, Warhead warhead, DroneEntity drone, @Nullable Entity culprit) {
		//? if >=1.21.11 {
		DroppedWarheadEntity bomb = ModEntities.DROPPED_WARHEAD.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		//?} else {
		/*DroppedWarheadEntity bomb = ModEntities.DROPPED_WARHEAD.create(level);
		*///?}
		if (bomb == null) {
			return null;
		}
		bomb.setItem(WarheadItem.stack(warhead));
		bomb.setOwner(culprit);
		bomb.sourceDrone = drone.getId();
		bomb.setPos(drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET - DROP_OFFSET, drone.getZ());
		bomb.setDeltaMovement(drone.getDeltaMovement());
		return bomb;
	}

	@Override
	protected Item getDefaultItem() {
		return ModItems.HE_WARHEAD;
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return entity.getId() != sourceDrone && !(entity instanceof DroppedWarheadEntity) && super.canHitEntity(entity);
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}
		Warhead warhead = WarheadItem.of(getItem());
		Vec3 v = getDeltaMovement();
		Vec3 axis = v.lengthSqr() > 1e-6 ? v.normalize() : new Vec3(0, -1, 0);
		Vec3 at = result.getLocation();
		discard();
		if (warhead != null) {
			WarheadEffects.detonate(level, warhead, this, getOwner(), at, axis);
		}
	}
}
