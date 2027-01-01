package net.blockflight.npc;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.DroneItem;
import net.blockflight.physics.Frame;
import net.blockflight.physics.TiltBox;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.server.Grounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
//? if >=1.21.11 {
import net.minecraft.world.entity.EntitySpawnReason;
//?}
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * A mob that flies drones ({@link DronePilots}). Its drones are items in its own inventory, which Minecraft saves with it. It takes one out, sets it down beside itself
 * and flies it, one at a time, and packs it in again when it's back. A scout that it can't fly on, because it's needed for another drone or dead, comes home by itself,
 * as with a real one's GPS Rescue.
 */
abstract class Pilot {
	/** How far (blocks) a scout sees. */
	static final double SIGHT = 40;
	/** What it circles at: this far out and this far up (blocks), this fast (blocks a second). */
	static final double RADIUS = 22;
	static final double HEIGHT = 22;
	static final double SPEED = 9;
	/** How fast one flies to a spot. */
	static final double FAST = 17;
	/** With nobody this near (blocks) it packs its drones in. */
	private static final double ALONE = 80;
	/** How long (ticks) after it has last said so it still counts as a pilot, and until a drone that doesn't move any more is taken in. */
	private static final int SILENT = 5;
	private static final int STUCK = 100;

	/** A drone in the air, and its flight. */
	record Air(DroneEntity drone, NpcFlight flight) {
		/** It has landed, fallen, or somebody has shot it. */
		boolean over() {
			return drone.isRemoved() || flight.state() != NpcFlight.State.FLYING;
		}
	}

	final Mob mob;
	/** The one it's flying, by radio. */
	@Nullable Air flying;
	/** Those that fly home by themselves. */
	private final List<Air> homeward = new ArrayList<>();
	/** Ticks until it does something again. */
	int wait = 40;
	private int silent;

	Pilot(Mob mob) {
		this.mob = mob;
	}

	/** It's still a pilot, and its AI is running. */
	void present() {
		silent = 0;
	}

	ServerLevel level() {
		return (ServerLevel) mob.level();
	}

	SimpleContainer bag() {
		return ((InventoryCarrier) mob).getInventory();
	}

	/** Whose drones these are (null: no player's). */
	abstract @Nullable UUID owner();

	/** Who gets the kills. */
	abstract UUID culprit();

	/** What it does while it isn't flying, and how it uses what its drone sees. */
	abstract void work();

	/** The channel its scouts send their video on (0..7). */
	abstract int channel();

	/** Once a server tick. False: it's not a pilot any more. */
	final boolean tick() {
		long now = level().getGameTime();
		if (flying != null && !flying.over() && flying.flight.stuck(now, STUCK)) {
			pack(flying.drone);
			flying = null;
			wait = 100;
		}
		followHomeward(now);
		if (flying != null && flying.over()) {
			Air over = flying;
			flying = null;
			down(over);
		}
		if (!mob.isAlive() || mob.isRemoved()) {
			gone();
			return false;
		}
		if (++silent > SILENT || !DronePilots.isPilot(mob)) {
			// It has lost its radio or its goggles, or its chunk has stopped.
			gone();
			return false;
		}
		if (level().getNearestPlayer(mob, ALONE) == null) {
			takeIn();
			return true;
		}
		if (wait > 0) wait--;
		work();
		return true;
	}

	private void followHomeward(long now) {
		for (Iterator<Air> it = homeward.iterator(); it.hasNext(); ) {
			Air air = it.next();
			boolean stuck = !air.over() && air.flight.stuck(now, STUCK);
			if (!air.over() && !stuck) continue;
			it.remove();
			if (stuck) pack(air.drone);
			if (mob.isAlive() && !mob.isRemoved()) down(air);
		}
	}

	/** A flight is over: if the drone is back, it's packed in again. */
	private void down(Air air) {
		if (air.flight.state() == NpcFlight.State.LANDED && !air.drone.isRemoved()) pack(air.drone);
		landed(air);
	}

	void landed(Air air) {
	}

	/** Without a pilot: the scout comes home, anything else falls. */
	private void gone() {
		if (flying != null) {
			if (flying.drone.isPayloadArmed()) {
				flying.flight.letGo(flying.drone);
			} else {
				sendHome(flying);
			}
			flying = null;
		}
		if (mob.isDeadOrDying()) dropAll();
	}

	/** Everything that's left in its bag falls to the ground. */
	private void dropAll() {
		for (ItemStack stack : bag().removeAllItems()) {
			drop(stack);
		}
	}

	void drop(ItemStack stack) {
		//? if >=1.21.2 {
		mob.spawnAtLocation(level(), stack);
		//?} else {
		/*mob.spawnAtLocation(stack);
		*///?}
	}

	// ------------------------------------------------------------------ drones

	/** The first drone in its bag that's like this, or -1. */
	int find(Predicate<ItemStack> like) {
		for (int i = 0; i < bag().getContainerSize(); i++) {
			ItemStack s = bag().getItem(i);
			if (flyable(s) && like.test(s)) return i;
		}
		return -1;
	}

	int count(Predicate<ItemStack> like) {
		int n = 0;
		for (int i = 0; i < bag().getContainerSize(); i++) {
			ItemStack s = bag().getItem(i);
			if (flyable(s) && like.test(s)) n += s.getCount();
		}
		return n;
	}

	static boolean plain(ItemStack drone) {
		return DroneItem.warhead(drone) == null;
	}

	static boolean loaded(ItemStack drone) {
		return DroneItem.warhead(drone) != null;
	}

	/** A 5" with a pack and four good props, by radio, and without a dropper or a dummy. */
	static boolean flyable(ItemStack stack) {
		return stack.getItem() instanceof DroneItem d && d.frame() == Frame.FIVE && DroneItem.batteryCharge(stack) != null && !broken(stack)
			&& !ItemData.has(stack, ModComponents.DROPPER) && !ItemData.has(stack, ModComponents.DUMMY) && !"fiber".equals(ItemData.get(stack, ModComponents.VTX));
	}

	/** One of its props is so bad that it would fall. */
	static boolean broken(ItemStack drone) {
		return ItemData.getOrDefault(drone, ModComponents.PROP_HEALTH, List.of()).stream().anyMatch(p -> p < NpcFlight.PROP);
	}

	/** The way that a drone takes from where it stands. */
	interface Way {
		FlightPath from(Vector3d home);
	}

	/**
	 * Takes a drone out of the bag, sets it down beside it and sends it on its way.
	 *
	 * @param middle what a scout keeps its nose to; null: this one flies to a spot, and doesn't come back
	 * @return the drone, or null if there's no room under the open sky
	 */
	@Nullable DroneEntity launch(int slot, Way way, @Nullable Vector3d middle) {
		Vec3 pad = pad();
		if (pad == null) {
			return null;
		}
		//? if >=1.21.11 {
		DroneEntity drone = ModEntities.DRONE.create(level(), EntitySpawnReason.MOB_SUMMONED);
		//?} else {
		/*DroneEntity drone = ModEntities.DRONE.create(level());
		*///?}
		if (drone == null) {
			return null;
		}
		drone.copyFromStack(bag().removeItem(slot, 1));
		drone.installBattery(1F);
		drone.setOwner(owner());
		double half = TiltBox.half(new Quaterniond(), drone.frame().hardware(), new Vector3d()).y;
		Vector3d home = new Vector3d(pad.x, pad.y + half + 0.01, pad.z);
		drone.setPos(home.x, home.y - DroneEntity.CENTER_OFFSET, home.z);
		drone.setInitialYaw(mob.getYHeadRot());
		level().addFreshEntity(drone);
		NpcFlight flight = new NpcFlight(way.from(home), middle == null, middle);
		drone.flyBy(flight, mob.getName().getString(), channel(), middle != null);
		if (middle == null) drone.armFor(culprit(), owner() == null);
		level().playSound(null, home.x, home.y, home.z, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 0.7F, 1.4F);
		flying = new Air(drone, flight);
		return drone;
	}

	/** Lets the scout that it's flying come home by itself. */
	void callBack() {
		if (flying != null) {
			sendHome(flying);
			flying = null;
		}
	}

	private void sendHome(Air air) {
		Vec3 pad = pad();
		Vector3d home = pad != null ? new Vector3d(pad.x, pad.y + 0.08, pad.z) : new Vector3d(mob.getX(), mob.getY() + mob.getBbHeight() + 0.2, mob.getZ());
		NpcFlight back = new NpcFlight(Routes.back(NpcFlight.position(air.drone), NpcFlight.velocity(air.drone), home, SPEED, Grounds.of(level())), false, null).after(air.flight);
		air.drone.flyBy(back, mob.getName().getString(), channel(), true);
		homeward.add(new Air(air.drone, back));
	}

	/** Puts a drone back into the bag. */
	private void pack(DroneEntity drone) {
		ItemStack stack = drone.droneStack();
		drone.discard();
		ItemStack left = bag().addItem(stack);
		if (!left.isEmpty()) drop(left);
	}

	/** All of its drones are back in its bag at once: nobody is near, or the world is being closed. */
	void takeIn() {
		if (flying != null) homeward.add(flying);
		flying = null;
		for (Air air : homeward) {
			if (!air.over()) pack(air.drone);
		}
		homeward.clear();
		wait = 100;
	}

	/** All of its drones that are in the air. */
	List<DroneEntity> inTheAir() {
		List<DroneEntity> all = new ArrayList<>();
		if (flying != null) all.add(flying.drone);
		homeward.forEach(air -> all.add(air.drone));
		return all;
	}

	/** A place beside it on the ground, with nothing but sky above. */
	private @Nullable Vec3 pad() {
		for (int far = 2; far <= 4; far++) {
			for (int i = 0; i < 8; i++) {
				double a = Math.toRadians(mob.getYHeadRot() + 90 + 45 * (i % 2 == 0 ? i / 2 : -(i + 1) / 2));
				int x = (int) Math.floor(mob.getX() + far * Math.cos(a));
				int z = (int) Math.floor(mob.getZ() + far * Math.sin(a));
				double y = Grounds.under(level(), new Vec3(x + 0.5, Math.max(mob.getY() + 1.2, Grounds.top(level(), x, z)) + 0.1, z + 0.5));
				BlockPos on = BlockPos.containing(x + 0.5, y - 0.01, z + 0.5);
				if (Math.abs(y - mob.getY()) > 1.6 || !level().getFluidState(on).isEmpty() || !level().getFluidState(on.above()).isEmpty()) continue;
				AABB room = new AABB(x, y + 0.02, z, x + 1, y + 1, z + 1);
				if (level().noCollision(room) && level().getEntities((Entity) null, room, e -> !e.isSpectator()).isEmpty()) return new Vec3(x + 0.5, y, z + 0.5);
			}
		}
		return null;
	}

	/** Whether there's a place beside it to start a drone from. */
	boolean hasRoom() {
		return pad() != null;
	}

	/** Whether nothing solid is between a drone and a place on somebody. One sees through glass, and through a net: that only stops drones, so it isn't the drone that's asked for. */
	private static boolean clear(DroneEntity drone, Vec3 to, Entity who) {
		Vec3 from = drone.position().add(0, DroneEntity.CENTER_OFFSET, 0);
		return drone.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
	}

	/** Whether a drone sees something: it's near enough, and its eyes or its middle aren't hidden. */
	static boolean sees(DroneEntity drone, Entity e) {
		return drone.distanceToSqr(e) < SIGHT * SIGHT && !e.isInvisible() && (clear(drone, e.getEyePosition(), e) || clear(drone, e.getBoundingBox().getCenter(), e));
	}
}
