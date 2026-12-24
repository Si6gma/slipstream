package com.si6gma.slipstream.wind;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WindWeatherTest {

  private static final long NOON = 6000;
  private static final long MIDNIGHT = 18000;

  private static double meanSpeed(double rain, double thunder) {
    double total = 0.0;
    for (long t = 0; t < 4000; t++) {
      WindWeather w = WindWeather.at(t, NOON, rain, thunder, true);
      total += Math.hypot(w.east(), w.south());
    }
    return total / 4000;
  }

  @Test
  void stormsBlowHarderThanRainAndRainHarderThanSun() {
    assertTrue(meanSpeed(1, 0) > meanSpeed(0, 0) * 1.2);
    assertTrue(meanSpeed(1, 1) > meanSpeed(1, 0) * 1.2);
  }

  @Test
  void theSunOnlyLiftsAirOnClearDays() {
    assertTrue(WindWeather.at(0, NOON, 0, 0, true).sun() > 0.0);
    assertEquals(0.0, WindWeather.at(0, MIDNIGHT, 0, 0, true).sun());
    assertEquals(0.0, WindWeather.at(0, NOON, 1, 0, true).sun());
    assertEquals(0.0, WindWeather.at(0, NOON, 0, 0, false).sun());
  }

  @Test
  void theWindNeverJumps() {
    WindWeather last = WindWeather.at(0, NOON, 1, 1, true);
    for (long t = 1; t < 50000; t++) {
      WindWeather next = WindWeather.at(t, NOON, 1, 1, true);
      double jump = Math.hypot(next.east() - last.east(), next.south() - last.south());
      assertTrue(jump < 0.02, "jumped " + jump + " at " + t);
      last = next;
    }
  }
}
