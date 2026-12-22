package net.blockflight.osd;

import java.util.ArrayList;
import java.util.List;

/**
 * The best and worst of one flight, from arming to disarming. The OSD sums them up after the flight, like Betaflight's
 * post-flight statistics.
 */
public final class FlightStats {
	/** Shorter flights (s) get no summary: someone just tried the arm switch. */
	static final double MIN_SECONDS = 3;

	private double seconds;
	/** m/s, any direction. */
	private double maxSpeed;
	/** m above the launch point, and away from it. */
	private double maxAltitude;
	private double maxDistance;
	/** Whether the pack is simulated; its highest current (A), lowest voltage (V, 0 = none seen yet), use (mAh) and cells. */
	private boolean battery;
	private double maxCurrent;
	private double minVoltage;
	private double usedMah;
	private double mahAtStart;
	private int cells;

	/** A flight begins, with this much already drawn from the pack. */
	public void start(double mahDrawn) {
		seconds = 0;
		maxSpeed = 0;
		maxAltitude = 0;
		maxDistance = 0;
		battery = false;
		maxCurrent = 0;
		minVoltage = 0;
		usedMah = 0;
		mahAtStart = mahDrawn;
	}

	/** The next {@code dt} seconds of it: speed (m/s), and altitude and distance (m) from the launch point. */
	public void fly(double dt, double speed, double altitude, double distance) {
		seconds += dt;
		maxSpeed = Math.max(maxSpeed, speed);
		maxAltitude = Math.max(maxAltitude, altitude);
		maxDistance = Math.max(maxDistance, distance);
	}

	/** The pack meanwhile: current (A), voltage (V, 0 = not known yet), what it has given since it was plugged in, cells. */
	public void pack(double current, double voltage, double mahDrawn, int cells) {
		battery = true;
		this.cells = Math.max(1, cells);
		maxCurrent = Math.max(maxCurrent, current);
		if (voltage > 0) minVoltage = minVoltage > 0 ? Math.min(minVoltage, voltage) : voltage;
		usedMah = Math.max(0, mahDrawn - mahAtStart);
	}

	/** Whether the flight was long enough to sum up. */
	public boolean worthShowing() {
		return seconds >= MIN_SECONDS;
	}

	/** The summary, a line each. */
	public List<String> lines(boolean metric, boolean perCell) {
		List<String> lines = new ArrayList<>();
		int s = (int) seconds;
		lines.add(String.format("LAST FLIGHT %02d:%02d", s / 60, s % 60));
		lines.add("MAX SPEED " + (metric ? Math.round(maxSpeed * 3.6) + " KM/H" : Math.round(maxSpeed * 2.237) + " MPH"));
		lines.add("MAX ALT " + length(maxAltitude, metric));
		lines.add("MAX DIST " + length(maxDistance, metric));
		if (battery) {
			lines.add(String.format("MAX CURRENT %.1fA", maxCurrent));
			lines.add(perCell ? String.format("MIN CELL %.2fV", minVoltage / cells) : String.format("MIN VOLTAGE %.1fV", minVoltage));
			lines.add("USED " + Math.round(usedMah) + "mAh");
		}
		return lines;
	}

	private static String length(double metres, boolean metric) {
		return metric ? Math.round(metres) + "m" : Math.round(metres * 3.281) + "ft";
	}
}
