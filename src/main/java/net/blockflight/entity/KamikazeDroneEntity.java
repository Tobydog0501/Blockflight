package net.blockflight.entity;

import java.util.UUID;
import net.blockflight.config.ServerConfig;
import net.blockflight.physics.KamikazePayload;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
//? if >=1.21.2 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?} else {
/*import net.minecraft.nbt.CompoundTag;
*///?}
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * A drone carrying an explosive payload. It is always a real entity (never flown as Freecam).
 *
 * <p>Whether the payload is armed lives on the pilot's client, like motor arming. When the payload is armed and the
 * drone hits something nose-first or the pilot presses Detonate, the client asks the server to detonate.
 *
 * <p>The client also tells the server when the payload is armed or made safe, so a drone that is shot down (or
 * blown up, or hit) with its payload armed goes off where it is instead of dropping as an item. Leaving the goggles
 * doesn't make the payload safe: the drone falls, and goes off as soon as it touches a block. A new flight starts
 * safe, so putting the goggles back on before that defuses it.
 *
 * <p>The payload's size (its blast power, see {@link KamikazePayload}) comes from the item it was placed from and goes
 * back onto the item when it is picked up or dropped. It is synced, since the pilot's client flies with its weight.
 */
public class KamikazeDroneEntity extends DroneEntity {
	private static final EntityDataAccessor<Integer> DATA_PAYLOAD_POWER = SynchedEntityData.defineId(KamikazeDroneEntity.class, EntityDataSerializers.INT);

	/**
	 * Server side: the payload is armed. Set by the pilot, and kept when they leave. Not saved (a reloaded world has it
	 * safe); every new flight starts safe.
	 */
	private boolean payloadArmed;
	/** Who armed the payload, credited with the blast after they left the goggles. */
	private @Nullable UUID armedBy;

	public KamikazeDroneEntity(EntityType<? extends KamikazeDroneEntity> type, Level level) {
		super(type, level);
	}

	@Override
	//? if >=1.20.5 {
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
	//?} else {
	/*protected void defineSynchedData() {
		super.defineSynchedData();
		SynchedEntityData builder = entityData;
	*///?}
		builder.define(DATA_PAYLOAD_POWER, KamikazePayload.DEFAULT_POWER);
	}

	@Override
	protected Item droneItem() {
		return ModItems.KAMIKAZE_DRONE;
	}

	@Override
	protected ItemStack droneStack() {
		ItemStack stack = super.droneStack();
		ItemData.set(stack, ModComponents.KAMIKAZE_PAYLOAD, getPayloadPower());
		return stack;
	}

	@Override
	public void copyFromStack(ItemStack stack) {
		super.copyFromStack(stack);
		setPayloadPower(ItemData.getOrDefault(stack, ModComponents.KAMIKAZE_PAYLOAD, defaultPayloadPower()));
	}

	/** The strongest payload this kind of drone carries. */
	public int maxPayloadPower() {
		return KamikazePayload.MAX_POWER;
	}

	/** The payload of a drone (or item) that doesn't say. */
	public int defaultPayloadPower() {
		return KamikazePayload.DEFAULT_POWER;
	}

	/** The payload's blast power, 1..{@link #maxPayloadPower()}. */
	public int getPayloadPower() {
		return getEntityData().get(DATA_PAYLOAD_POWER);
	}

	public void setPayloadPower(int power) {
		getEntityData().set(DATA_PAYLOAD_POWER, KamikazePayload.clamp(power, maxPayloadPower()));
		payloadChanged();
	}

	/** How strong the blast will be: the payload, but never more than the server allows. */
	public float blastPower() {
		return Math.min(getPayloadPower(), ServerConfig.get().kamikazeMaxExplosionPower);
	}

	@Override
	public double payloadGrams() {
		return KamikazePayload.grams(getPayloadPower());
	}

	@Override
	public void setPilot(@Nullable UUID pilot) {
		super.setPilot(pilot);
		if (pilot != null) {
			// A new flight starts safe (same as on the client). Leaving keeps an armed payload armed.
			payloadArmed = false;
			armedBy = null;
		}
	}

	public boolean isPayloadArmed() {
		return payloadArmed;
	}

	public void setPayloadArmed(boolean armed) {
		payloadArmed = armed && getPilot() != null;
		armedBy = payloadArmed ? getPilot() : null;
	}

	/** Left behind with the payload armed: it goes off at the first touch. */
	@Override
	protected boolean onUnpilotedContact(ServerLevel level, Vector3dc center) {
		if (!payloadArmed) {
			return false;
		}
		detonate(level, culprit(level, null), center.x(), center.y(), center.z());
		return true;
	}

	/**
	 * Armed: the hit sets the payload off, credited to whoever hit it if that's a player, else the pilot (so a mob
	 * shooting the drone down doesn't steal the pilot's kills). Safe: breaks like any drone.
	 */
	@Override
	protected String destroy(ServerLevel level, DamageSource source, boolean shot) {
		if (!payloadArmed) {
			return super.destroy(level, source, shot);
		}
		detonate(level, culprit(level, source.getEntity()), getX(), getY() + CENTER_OFFSET, getZ());
		return shot ? "message.blockflight.shot_down_detonated" : "message.blockflight.drone_destroyed_detonated";
	}

	/**
	 * Who a blast counts for: a player who set it off, else the pilot, else whoever armed it (if they're online), else
	 * whatever set it off (e.g. the mob that shot it down).
	 */
	private @Nullable Entity culprit(ServerLevel level, @Nullable Entity hitBy) {
		if (hitBy instanceof Player) {
			return hitBy;
		}
		UUID id = getPilot() != null ? getPilot() : armedBy;
		Player player = id != null ? level.getServer().getPlayerList().getPlayer(id) : null;
		return player != null ? player : hitBy;
	}

	/**
	 * Blows up the payload at the given point, as strong as the payload (up to the server's cap). Kills are credited to
	 * {@code culprit} (normally the pilot).
	 */
	public void detonate(ServerLevel level, @Nullable Entity culprit, double x, double y, double z) {
		// Gone first, or the blast would "destroy" this drone and drop it as an item.
		discard();
		float power = blastPower();
		if (power <= 0) {
			return;
		}
		level.explode(this, level.damageSources().explosion(this, culprit), null, x, y, z, power, false,
			ServerConfig.get().kamikazeBreaksBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}

	//? if >=1.21.2 {
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("payload_power", getPayloadPower());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		// Drones saved before 0.3.4 have no payload size: they carried the default.
		setPayloadPower(input.getIntOr("payload_power", defaultPayloadPower()));
	}
	//?} else {
	/*@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("payload_power", getPayloadPower());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setPayloadPower(tag.contains("payload_power") ? tag.getInt("payload_power") : defaultPayloadPower());
	}
	*///?}
}
