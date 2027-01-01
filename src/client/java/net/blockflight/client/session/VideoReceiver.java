package net.blockflight.client.session;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads;
import net.blockflight.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Watching someone else's FPV video: with goggles on, tune to a channel (R1..R8) and see what the pilot on it sees.
 * The picture gets snowy with distance, terrain, jammers and other transmitters on the same channel.
 */
public final class VideoReceiver {
	private static final VideoReceiver INSTANCE = new VideoReceiver();
	/** Ticks without video before watching ends by itself. */
	private static final int LOST_TICKS = 40;

	private final SignalModel signal = new SignalModel();
	private @Nullable DroneEntity watched;
	private int channel;
	private int lostTicks;
	private double interference;

	public static VideoReceiver get() {
		return INSTANCE;
	}

	private VideoReceiver() {
	}

	public boolean watching() {
		return watched != null;
	}

	public @Nullable DroneEntity drone() {
		return watched;
	}

	public SignalModel signal() {
		return signal;
	}

	/** Starts watching the channel set in the menu, or stops watching. */
	public void toggle() {
		if (watching()) {
			stop();
		} else {
			start();
		}
	}

	private void start() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || FpvSession.get().active()) {
			return;
		}
		ModPayloads.ServerRules2S2C rules = FpvSession.get().rules2();
		if (rules == null) {
			say(Component.translatable("message.blockflight.watch_needs_server"));
			return;
		}
		if (!rules.allowSpectating()) {
			say(Component.translatable("message.blockflight.watch_disabled"));
			return;
		}
		if (rules.requireGoggles() && !mc.player.isCreative() && !mc.player.isSpectator()
			&& !mc.player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES)) {
			say(Component.translatable("message.blockflight.watch_need_goggles"));
			return;
		}
		channel = ClientConfig.get().videoChannel;
		DroneEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (DroneEntity d : transmitting(mc)) {
			double dist = d.distanceToSqr(mc.player);
			if (d.videoChannel() == channel && dist < bestDist) {
				best = d;
				bestDist = dist;
			}
		}
		if (best == null) {
			String inUse = inUse(mc);
			say(inUse.isEmpty()
				? Component.translatable("message.blockflight.no_video", DroneEntity.channelName(channel))
				: Component.translatable("message.blockflight.no_video_in_use", DroneEntity.channelName(channel), inUse));
			return;
		}
		watched = best;
		lostTicks = 0;
		signal.reset();
		mc.setCameraEntity(best);
		say(Component.translatable("message.blockflight.watching", DroneEntity.channelName(channel), best.pilotName()));
	}

	public void stop() {
		Minecraft mc = Minecraft.getInstance();
		if (watched == null) {
			return;
		}
		watched = null;
		if (mc.player != null && !FpvSession.get().active()) {
			mc.setCameraEntity(mc.player);
		}
	}

	/** Called every client tick. */
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (watched == null) {
			return;
		}
		if (mc.player == null || mc.level == null || FpvSession.get().active()) {
			watched = null;
			return;
		}
		DroneEntity d = watched;
		boolean live = !d.isRemoved() && d.level() == mc.level && d.isPiloted() && d.videoChannel() == channel
			&& ClientConfig.get().videoChannel == channel;
		if (!live) {
			if (d.isRemoved() || d.level() != mc.level || ClientConfig.get().videoChannel != channel || ++lostTicks > LOST_TICKS) {
				if (d.isRemoved() && d.level() == mc.level) {
					LostVideo.start(); // the drone is gone (shot down, blown up): a second of snow, then goggles off
				}
				stop();
				say(Component.translatable("message.blockflight.video_lost"));
			}
			return;
		}
		lostTicks = 0;
		Vec3 eye = mc.player.getEyePosition();
		Vec3 pos = d.position().add(0, DroneEntity.CENTER_OFFSET, 0);
		ModPayloads.ServerRules2S2C rules = FpvSession.get().rules2();
		int range = rules != null ? rules.maxRange() : 160;
		interference = interference(mc, eye, pos, d, channel);
		signal.update(mc.level, eye, LinkedMast.antenna(mc, eye), pos, range, Conditions.blocksWeakenSignal(FpvSession.Kind.ENTITY),
			Conditions.signalLoss(FpvSession.Kind.ENTITY), false, false, d.jam(), interference, d.effectiveVtx());
	}

	/** Piloted drones that transmit video, around the player. */
	public static List<DroneEntity> transmitting(Minecraft mc) {
		List<DroneEntity> out = new ArrayList<>();
		if (mc.level == null) {
			return out;
		}
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof DroneEntity d && d.isPiloted() && d.videoChannel() >= 0 && !d.isRemoved()) {
				out.add(d);
			}
		}
		return out;
	}

	/** "R1 Steve, R5 Alex": the channels in use nearby, for the menu and messages. */
	public static String inUse(Minecraft mc) {
		StringBuilder sb = new StringBuilder();
		for (DroneEntity d : transmitting(mc)) {
			if (FpvSession.get().active() && d == FpvSession.get().drone()) {
				continue;
			}
			if (!sb.isEmpty()) sb.append(", ");
			sb.append(DroneEntity.channelName(d.videoChannel())).append(' ').append(d.pilotName());
		}
		return sb.toString();
	}

	/**
	 * Static (0..1) from other drones transmitting on the same channel, as received at rx. The stronger signal (the
	 * closer drone) wins; an equally strong one drowns most of the picture.
	 */
	public static double interference(Minecraft mc, Vec3 rx, Vec3 own, @Nullable DroneEntity ownDrone, int channel) {
		if (channel < 0 || mc.level == null) {
			return 0;
		}
		double ownStrength = 1 / Math.max(1, rx.distanceToSqr(own));
		double others = 0;
		for (DroneEntity d : transmitting(mc)) {
			if (d != ownDrone && d.videoChannel() == channel) {
				others += 1 / Math.max(1, rx.distanceToSqr(d.position()));
			}
		}
		if (others == 0) {
			return 0;
		}
		double ratio = others / ownStrength;
		return Math.min(1, 1.6 * ratio / (1 + ratio));
	}

	/** The pilot whose drone spoils the picture on this channel the most, as received at rx, or null if nobody else is on it. */
	public static @Nullable DroneEntity disturber(Minecraft mc, Vec3 rx, @Nullable DroneEntity ownDrone, int channel) {
		DroneEntity nearest = null;
		if (channel >= 0) {
			for (DroneEntity d : transmitting(mc)) {
				if (d != ownDrone && d.videoChannel() == channel && (nearest == null || rx.distanceToSqr(d.position()) < rx.distanceToSqr(nearest.position()))) {
					nearest = d;
				}
			}
		}
		return nearest;
	}

	/** The next channel that nobody around uses, or the one with the least static, or -1 if none is clearly better than {@code channel}. */
	static int betterChannel(Minecraft mc, Vec3 rx, Vec3 own, DroneEntity ownDrone, int channel) {
		int best = -1;
		double least = interference(mc, rx, own, ownDrone, channel) * 0.7;
		for (int i = 1; i < DroneEntity.VIDEO_CHANNELS && least > 0; i++) {
			int other = (channel + i) % DroneEntity.VIDEO_CHANNELS;
			double there = interference(mc, rx, own, ownDrone, other);
			if (there < least) {
				least = there;
				best = other;
			}
		}
		return best;
	}

	private static void say(Component message) {
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		mc.gui.hud.setOverlayMessage(message, false);
		//?} else {
		/*mc.gui.setOverlayMessage(message, false);
		*///?}
	}
}
