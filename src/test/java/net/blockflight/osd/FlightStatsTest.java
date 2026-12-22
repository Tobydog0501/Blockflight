package net.blockflight.osd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FlightStatsTest {
	private Locale locale;

	@BeforeEach
	void pointAsDecimalSeparator() {
		locale = Locale.getDefault();
		Locale.setDefault(Locale.ROOT);
	}

	@AfterEach
	void restoreLocale() {
		Locale.setDefault(locale);
	}

	private static FlightStats flight() {
		FlightStats s = new FlightStats();
		s.start(300);
		s.pack(2, 0, 300, 6); // no voltage worked out yet
		for (int i = 0; i < 75; i++) {
			s.fly(1, i == 20 ? 25 : 10, i == 30 ? 42.4 : -3, i == 40 ? 118 : 50);
			s.pack(i == 20 ? 96 : 20, i == 21 ? 19.8 : 23, 300 + i * 10, 6);
		}
		return s;
	}

	@Test
	void theBestAndWorstOfAFlight() {
		assertEquals(List.of("LAST FLIGHT 01:15", "MAX SPEED 90 KM/H", "MAX ALT 42m", "MAX DIST 118m", "MAX CURRENT 96.0A", "MIN VOLTAGE 19.8V",
			"USED 740mAh"), flight().lines(true, false));
		assertEquals(List.of("LAST FLIGHT 01:15", "MAX SPEED 56 MPH", "MAX ALT 139ft", "MAX DIST 387ft", "MAX CURRENT 96.0A", "MIN CELL 3.30V",
			"USED 740mAh"), flight().lines(false, true));
	}

	@Test
	void eachFlightStartsOver() {
		FlightStats s = flight();
		s.start(1040);
		assertFalse(s.worthShowing(), "just armed");
		for (int i = 0; i < 5; i++) s.fly(1, 5, 2, 8);
		assertTrue(s.worthShowing());
		assertEquals(List.of("LAST FLIGHT 00:05", "MAX SPEED 18 KM/H", "MAX ALT 2m", "MAX DIST 8m"), s.lines(true, false),
			"nothing left of the flight before, and no pack lines without a pack");
	}
}
