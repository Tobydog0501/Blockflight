package net.blockflight.server;

import java.util.function.LongSupplier;

/**
 * What the server knows about one player's Freecam: the question it asked last, a random number, and what came back. {@link FreecamCheck} does the
 * rest. There's no Minecraft in here, so that it can be tested by itself.
 */
public final class FreecamWatch {
	/** How often the server asks (ticks). */
	public static final int ASK_TICKS = 200;
	/** Without a right answer for this long (ticks), the player's game can't or won't say. */
	public static final int SILENT_TICKS = 600;

	public enum State {
		/** It hasn't answered yet, but still may. */
		WAITING,
		/** Its Freecam is off. */
		OFF,
		/** Its Freecam is on: chosen, or in the air. */
		ON,
		/** No right answer for too long. */
		SILENT;

		/** Whether the check has failed. */
		public boolean fails() {
			return this == ON || this == SILENT;
		}
	}

	private final LongSupplier numbers;
	private State state = State.WAITING;
	private long question;
	private boolean asked;
	private int sinceAsked;
	private int sinceAnswer;

	public FreecamWatch(LongSupplier numbers) {
		this.numbers = numbers;
	}

	/** Forgets what it knows, and asks again on the next tick. */
	public void restart() {
		state = State.WAITING;
		asked = false;
		sinceAnswer = 0;
	}

	/** Once a tick. True when the player's game should get the new {@link #question}. */
	public boolean tick() {
		if (++sinceAnswer >= SILENT_TICKS) {
			state = State.SILENT;
		}
		if (asked && ++sinceAsked < ASK_TICKS) {
			return false;
		}
		question = numbers.getAsLong();
		asked = true;
		sinceAsked = 0;
		return true;
	}

	/** An answer. It only counts with the number of the last question: any other was made up, or belongs to an older one. */
	public boolean answer(long number, boolean off) {
		if (!asked || number != question) {
			return false;
		}
		sinceAnswer = 0;
		state = off ? State.OFF : State.ON;
		return true;
	}

	public long question() {
		return question;
	}

	public State state() {
		return state;
	}
}
