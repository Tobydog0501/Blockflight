package net.blockflight.client.radar;

import net.blockflight.item.DirectionFinderItem;
import net.blockflight.network.ModPayloads.FinderS2C;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/** What the Direction Finder in the player's hand hears. The server says it ten times a second; the meter and the beeps follow it smoothly. */
public final class FinderReading {
	/** Without a word from the server for this long (ticks) it hears nothing. */
	private static final int LOST_TICKS = 20;
	/** How much of the way to what it hears the meter goes in a tick. */
	private static final double QUICK = 0.6;
	/** The mark at the loudest there was stays for this long (ticks), then it falls by so much a tick (dB). */
	private static final int MARK_TICKS = 40;
	private static final double MARK_FALL = 0.6;

	private static boolean held;
	private static boolean off;
	/** The last that the server said (dB; less than 0: nothing), and how many ticks ago. */
	private static double heard = -1;
	private static int age;
	private static double shown;
	private static double shownBefore;
	private static double mark;
	private static int markAge;

	private FinderReading() {
	}

	public static void receive(FinderS2C p) {
		off = p.isOff();
		heard = p.db();
		age = 0;
	}

	public static void tick(@Nullable LocalPlayer player) {
		held = player != null && DirectionFinderItem.held(player);
		if (!held) {
			clear();
			return;
		}
		if (++age > LOST_TICKS) {
			heard = -1;
			off = false;
		}
		shownBefore = shown;
		shown += (Math.max(0, heard) - shown) * QUICK;
		if (shown >= mark) {
			mark = shown;
			markAge = 0;
		} else if (++markAge > MARK_TICKS) {
			mark = Math.max(shown, mark - MARK_FALL);
		}
	}

	public static void clear() {
		held = false;
		off = false;
		heard = -1;
		age = 0;
		shown = shownBefore = mark = 0;
		markAge = 0;
	}

	/** Whether the player has a finder in a hand. */
	public static boolean held() {
		return held;
	}

	/** Whether finders are off on this server. */
	public static boolean off() {
		return off;
	}

	/** Whether it hears a radio. */
	public static boolean hears() {
		return held && heard >= 0;
	}

	/** How loud it is (dB), between the last tick and this one. */
	public static double db(float partialTick) {
		return shownBefore + (shown - shownBefore) * partialTick;
	}

	/** The loudest it has been in the last two seconds (dB). */
	public static double mark() {
		return mark;
	}
}
