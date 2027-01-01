package net.blockflight.client.radar;

import java.util.List;
import net.blockflight.Blockflight;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.radar.RadarTracks;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Draws a radar's scope, north up, 96 x 96 pixels: range rings every quarter of the range, the beam turning once a
 * second, the drones it plotted (red, or green for the radar owner's) with their height above the radar, and the enemies that scouts
 * have marked (orange). Everything is a piece of one texture (tools/gen_textures.py), so the HUD and the Radar Screen block draw it the same way on every
 * version.
 */
public final class RadarScope {
	public static final Identifier TEXTURE = Blockflight.id("textures/gui/radar.png");
	public static final int TEXTURE_SIZE = 128;
	/** Width and height of the scope. */
	public static final int SIZE = 96;
	private static final int CENTER = SIZE / 2;
	/** Pixels from the center to the outer ring, which is the radar's range. */
	private static final int RADIUS = 44;

	// Where things are in the texture.
	private static final int SWEEP_U = 96;
	private static final int SWEEP_W = 24;
	private static final int SWEEP_H = 44;
	private static final int DOT = 5;
	private static final int DOT_U = 96;
	private static final int DOT_V = 48;
	private static final int DOT_STEP = 6;
	private static final int YOU_U = 114;
	private static final int SPOT_V = 60;
	/** A mark fades after this many ticks, and once more after twice as many. */
	private static final int SPOT_FADES = 30;
	private static final int DIGIT_W = 3;
	private static final int DIGIT_H = 5;
	private static final int DIGIT_V = 100;
	private static final int PLUS = 10;
	private static final int FRIEND_DIGITS_U = 48;
	private static final int MESSAGE_H = 10;
	private static final int NO_RADAR_V = 106;
	private static final int NO_RADAR_W = 64;
	private static final int NO_SIGNAL_V = 117;
	private static final int NO_SIGNAL_W = 74;

	/** What the scope is drawn on. */
	public interface Canvas {
		/**
		 * Draws the w x h piece of the texture at u, v. Its top left corner is at ox, oy from the point x, y, and the
		 * whole thing is turned clockwise around that point.
		 */
		void draw(float x, float y, float degrees, float ox, float oy, int w, int h, int u, int v);
	}

	/** Where the person reading a map is, from the radar (blocks), and which way they look (Minecraft yaw). */
	public record Reader(double dx, double dz, float yaw) {
	}

	private RadarScope() {
	}

	/** Draws the scope. {@code time} is the game time with the partial tick, {@code p} null when nothing has come in. */
	public static void draw(Canvas c, @Nullable RadarS2C p, List<Spot> spots, double time, @Nullable Reader reader) {
		c.draw(0, 0, 0, 0, 0, SIZE, SIZE, 0, 0);
		if (p == null) {
			return;
		}
		if (p.status() != RadarS2C.OK || p.range() <= 0) {
			boolean unlinked = p.status() == RadarS2C.NO_RADAR;
			int w = unlinked ? NO_RADAR_W : NO_SIGNAL_W;
			c.draw(CENTER, CENTER, 0, -w / 2F, -MESSAGE_H / 2F, w, MESSAGE_H, 0, unlinked ? NO_RADAR_V : NO_SIGNAL_V);
			return;
		}
		double sweep = RadarTracks.sweepDegrees(time);
		c.draw(CENTER, CENTER, (float) sweep, -SWEEP_W, -SWEEP_H, SWEEP_W, SWEEP_H, SWEEP_U, 0);
		for (Spot s : spots) {
			double scale = RADIUS / Math.max(p.range(), Math.sqrt(s.dx() * s.dx() + s.dz() * s.dz())); // out of range: at the edge, that way
			int fade = Math.min(2, s.ago() / SPOT_FADES);
			c.draw(CENTER + Math.round(s.dx() * scale), CENTER + Math.round(s.dz() * scale), 0, -DOT / 2, -DOT / 2, DOT, DOT, DOT_U + fade * DOT_STEP, SPOT_V);
		}
		if (reader != null) {
			double dist = Math.sqrt(reader.dx * reader.dx + reader.dz * reader.dz);
			double scale = (double) RADIUS / Math.max(p.range(), dist); // out of range: at the edge, that way
			c.draw(CENTER + (float) (reader.dx * scale), CENTER + (float) (reader.dz * scale), reader.yaw + 180, -DOT / 2F, -DOT / 2F,
				DOT, DOT, YOU_U, DOT_V);
		}
		for (RadarTracks.Contact contact : p.contacts()) {
			drawContact(c, contact, p.range(), sweep);
		}
	}

	private static void drawContact(Canvas c, RadarTracks.Contact contact, int range, double sweep) {
		int x = CENTER + Math.round(contact.dx() / range * RADIUS);
		int y = CENTER + Math.round(contact.dz() / range * RADIUS);
		// Fresh when the beam has just passed, fading until it comes round again.
		double age = (sweep - RadarTracks.bearing(contact.dx(), contact.dz()) + 360) % 360;
		int fade = Math.min(2, (int) (age / 120));
		c.draw(x, y, 0, -DOT / 2, -DOT / 2, DOT, DOT, DOT_U + fade * DOT_STEP, DOT_V + (contact.friend() ? DOT_STEP : 0));
		String height = String.valueOf(Math.max(0, contact.height()));
		int width = (height.length() + 1) * (DIGIT_W + 1);
		int tx = x + DOT + width > CENTER + RADIUS ? x - DOT / 2 - 1 - width : x + DOT / 2 + 2;
		digit(c, tx, y, PLUS, contact.friend());
		for (int i = 0; i < height.length(); i++) {
			digit(c, tx + (i + 1) * (DIGIT_W + 1), y, height.charAt(i) - '0', contact.friend());
		}
	}

	private static void digit(Canvas c, int x, int y, int digit, boolean friend) {
		c.draw(x, y, 0, 0, -DIGIT_H / 2, DIGIT_W, DIGIT_H, (friend ? FRIEND_DIGITS_U : 0) + digit * (DIGIT_W + 1), DIGIT_V);
	}
}
