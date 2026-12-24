package net.blockflight.client.sound;

import net.blockflight.Blockflight;
import net.blockflight.block.AlarmBlock;
import net.blockflight.block.entity.AlarmBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The siren of one Drone Alarm. The recording (tools/gen_sounds.py) is a single wail, up from low and down again, played in a
 * loop while the alarm is on. Once it's off the siren runs down: it gets lower and fades away, unless the alarm goes off again
 * before it's silent. An alarm that's broken is silent at once.
 *
 * <p>Like {@link MotorSound} it starts quieter than 1, so it carries exactly as far as the {@code attenuation_distance} in
 * assets/blockflight/sounds.json.
 */
final class AlarmSound extends AbstractTickableSoundInstance {
	/** In sounds.json, not in the registry. Up to 0.9.0 the server sent a beep called "alarm" instead. */
	static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(Blockflight.id("siren"));
	/** How far it's heard, in blocks: must match sounds.json. */
	static final int RANGE = 128;
	/** Ticks until it's loud when it goes on (the recording starts low), and until it's silent when it's off. */
	private static final int START_TICKS = 6;
	private static final int STOP_TICKS = 50;
	/** Ticks to get back to full speed if the alarm goes on again while it runs down. */
	private static final int BACK_TICKS = 12;
	/** How low it gets while it runs down, relative to where it was. */
	private static final float STOP_PITCH = 0.62F;
	/** Sirens are never exactly alike: each one's pitch is up to this much off. */
	private static final float OFF_PITCH = 0.015F;

	private final AlarmBlockEntity alarm;
	private final float ownPitch;
	/** How loud it is, and how fast it turns: 0..1. */
	private float strength;
	private float speed = 1;

	AlarmSound(AlarmBlockEntity alarm) {
		super(EVENT, SoundSource.BLOCKS, RandomSource.create());
		this.alarm = alarm;
		BlockPos pos = alarm.getBlockPos();
		this.ownPitch = 1 + OFF_PITCH * (RandomSource.create(pos.asLong()).nextFloat() * 2 - 1);
		this.looping = true;
		this.delay = 0;
		this.volume = 0.01F;
		this.pitch = ownPitch;
		this.x = pos.getX() + 0.5;
		this.y = pos.getY() + 0.5;
		this.z = pos.getZ() + 0.5;
	}

	/** Whether its alarm was broken, or is in a world we've left. */
	boolean gone() {
		return alarm.isRemoved() || alarm.getLevel() != Minecraft.getInstance().level;
	}

	@Override
	public void tick() {
		if (gone()) {
			stop();
			return;
		}
		boolean on = alarm.getBlockState().getValue(AlarmBlock.POWERED);
		strength = Mth.clamp(strength + (on ? 1F / START_TICKS : -1F / STOP_TICKS), 0, 1);
		speed = Mth.clamp(speed + (on ? 1F / BACK_TICKS : -1F / STOP_TICKS), 0, 1);
		if (strength <= 0) {
			stop();
			return;
		}
		volume = strength;
		pitch = ownPitch * Mth.lerp(speed, STOP_PITCH, 1F);
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
