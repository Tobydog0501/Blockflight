package net.blockflight.client.render;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroneHitboxes;
import net.blockflight.entity.DroneHitboxes.Hanging;
import net.blockflight.item.DroneItem;
import net.blockflight.payload.DummyPayload;
import net.blockflight.payload.Loadout;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Everything that shows on a drone: its frame, the parts on it, the damage. Taken from a drone in the world or from one in the inventory. */
public final class DroneLook {
	public Frame frame = Frame.FIVE;
	/** A LiPo is in it. */
	public boolean pack;
	/** The video transmitter it flies with: each has its own antenna. */
	public Vtx vtx = Vtx.MW400;
	/** The warhead under it, by the name of its part (see {@link #part}), or null. */
	public @Nullable String warhead;
	/** The name of a Dummy Payload's part. */
	static final String DUMMY = "dummy";
	/** A Scout Component hangs there. */
	public boolean scout;
	/** Size of the warhead: 1 for 900 g (3 TNT), larger for heavier ones. */
	public float payloadScale = 1;
	public boolean dropper;
	/** The dropper's bombs by slot, the next to drop first: the names of their parts, see {@link #part}. */
	public String[] bombs = {};
	/** How much longer than normal its legs are (centimetres), to keep a big payload off the ground. */
	public float longerLegs;
	/** Health of the four props (0..1), front left, front right, rear left, rear right. */
	public final float[] props = {1, 1, 1, 1};
	/** The camera's uptilt (degrees). */
	public float cameraAngle = 30;
	/** How far the props have turned (radians), and how fast the motors run (0..1). */
	public float propAngle;
	public float motor;

	/** What a warhead is called in the model of the payloads (tools/models/payloads.py); as a small bomb for the dropper it's "bomb_" and this. Creative ones are purple. */
	public static String part(WarheadType type, boolean creative) {
		return type.id + (creative ? "_creative" : "");
	}

	/** A warhead's size on the drone, by its weight. */
	public static float payloadScale(double grams) {
		return (float) Math.cbrt(grams / 900.0);
	}

	/** Blocks in the unit of the models. */
	private static float centimetres(double blocks) {
		return (float) (blocks * 100);
	}

	public static DroneLook of(DroneEntity drone, float partialTicks) {
		DroneLook look = new DroneLook();
		look.frame = drone.frame();
		look.pack = drone.hasBattery();
		look.vtx = drone.effectiveVtx();
		if (drone.isKamikaze()) {
			look.warhead = part(drone.warheadType(), drone.creativeWarhead());
			look.payloadScale = payloadScale(drone.warheadGrams());
		} else if (drone.hasDummy()) {
			look.warhead = DUMMY;
			look.payloadScale = payloadScale(drone.warheadGrams());
		} else if (drone.isScout()) {
			look.scout = true;
		} else if (drone.hasDropper()) {
			look.dropper = true;
			look.bombs = new String[drone.bombCount()];
			for (int i = 0; i < look.bombs.length; i++) look.bombs[i] = part(drone.bombType(i), drone.creativeBomb(i));
		}
		look.longerLegs = centimetres(drone.hitboxes().longerLegs());
		FpvSession session = FpvSession.get();
		if (session.active() && session.drone() == drone) {
			// Spun per frame by the session: a freecam rig has no synced motor, and a paused replay doesn't tick.
			look.propAngle = session.propAngle();
			look.motor = (float) session.state().motor;
			look.cameraAngle = (float) ProfileStore.active().cameraAngle;
			look.pack |= session.kind() == FpvSession.Kind.FREECAM;
			// The props as the pilot flies them, not as last told to the server.
			for (int i = 0; i < 4; i++) look.props[i] = (float) session.state().propHealth[i];
		} else {
			look.propAngle = Mth.lerp(partialTicks, drone.propAngleO, drone.propAngle);
			look.motor = drone.getMotor();
			look.cameraAngle = drone.cameraAngle();
			for (int i = 0; i < 4; i++) look.props[i] = drone.syncedPropHealth(i);
		}
		return look;
	}

	public static DroneLook of(ItemStack stack) {
		DroneLook look = new DroneLook();
		if (stack.getItem() instanceof DroneItem item) look.frame = item.frame();
		look.pack = DroneItem.batteryCharge(stack) != null;
		Vtx part = Vtx.byId(ItemData.get(stack, ModComponents.VTX), null);
		look.vtx = part != null && part.betterThan(look.frame.vtx()) ? part : look.frame.vtx();
		Warhead warhead = DroneItem.warhead(stack);
		List<Warhead> load = ItemData.get(stack, ModComponents.DROPPER);
		Integer sand = warhead == null && load == null ? ItemData.get(stack, ModComponents.DUMMY) : null;
		if (sand != null) {
			look.warhead = DUMMY;
			look.payloadScale = payloadScale(DummyPayload.grams(sand));
		} else if (warhead == null && load == null && ItemData.has(stack, ModComponents.SCOUT)) {
			look.scout = true;
		}
		if (warhead != null) {
			look.warhead = part(warhead.type(), warhead.isCreative());
			look.payloadScale = payloadScale(warhead.grams());
		} else if (load != null) {
			look.dropper = true;
			look.bombs = load.stream().limit(Loadout.MAX_BOMBS).map(w -> part(w.type(), w.isCreative())).toArray(String[]::new);
		}
		Hanging hanging = warhead != null ? Hanging.of(warhead.type()) : sand != null ? Hanging.HE : look.dropper ? Hanging.DROPPER : look.scout ? Hanging.SCOUT : Hanging.NOTHING;
		look.longerLegs = centimetres(DroneHitboxes.legsCarrying(look.frame, hanging, warhead != null ? warhead.grams() : sand != null ? DummyPayload.grams(sand) : 0, look.bombs.length));
		List<Float> props = ItemData.get(stack, ModComponents.PROP_HEALTH);
		for (int i = 0; props != null && i < 4 && i < props.size(); i++) look.props[i] = props.get(i);
		return look;
	}

	// Minecraft compares what an item looks like, to draw it in the inventory only once.
	@Override
	public boolean equals(Object o) {
		return o instanceof DroneLook l && frame == l.frame && pack == l.pack && vtx == l.vtx && Objects.equals(warhead, l.warhead)
			&& payloadScale == l.payloadScale && dropper == l.dropper && scout == l.scout && Arrays.equals(bombs, l.bombs) && Arrays.equals(props, l.props)
			&& cameraAngle == l.cameraAngle && propAngle == l.propAngle && motor == l.motor;
	}

	@Override
	public int hashCode() {
		return Objects.hash(frame, pack, vtx, warhead, payloadScale, dropper, scout, Arrays.hashCode(bombs), Arrays.hashCode(props));
	}
}
