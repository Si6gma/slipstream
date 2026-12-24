package com.si6gma.slipstream.wind;

/**
 * How hard each cause of wind is blowing, in blocks per tick.
 *
 * @param east free wind toward positive x
 * @param south free wind toward positive z
 * @param sun air rising off sunlit ground
 * @param fire air rising off lava
 */
public record WindWeather(double east, double south, double sun, double fire) {

  private static final double CLEAR_WIND = 0.32;
  private static final double RAIN_WIND = 0.42;
  private static final double STORM_WIND = 0.58;

  private static final double SUN_LIFT = 1.15;
  private static final double FIRE_LIFT = 0.8;

  /** How much of the wind comes and goes in gusts. */
  private static final double CLEAR_GUSTS = 0.12;

  private static final double STORM_GUSTS = 0.3;

  private static final double DAY_TICKS = 24000.0;

  /** Sunrise and sunset are weak, but most of the day is good for soaring. */
  private static final double SUN_STEEPNESS = 1.5;

  /**
   * The weather at a moment. Everyone in a world shares its clock, so they share its wind too.
   *
   * @param gameTime ticks the world has run
   * @param dayTime time of day in ticks, 6000 at noon
   * @param rain 0 to 1
   * @param thunder 0 to 1
   * @param sunlit whether this dimension has a sun that rises
   */
  public static WindWeather at(
      long gameTime, long dayTime, double rain, double thunder, boolean sunlit) {
    double t = gameTime;
    // Periods that share no common multiple, so the wind wanders and never visibly repeats.
    double heading =
        1.9 * Math.sin(t / 17300.0) + 1.1 * Math.sin(t / 7100.0 + 2.0) + 0.3 * Math.sin(t / 1130.0);
    double steady = lerp(thunder, lerp(rain, CLEAR_WIND, RAIN_WIND), STORM_WIND);
    double gustiness = lerp(thunder, CLEAR_GUSTS, STORM_GUSTS);
    double gust =
        0.5 * Math.sin(t / 23.0) + 0.3 * Math.sin(t / 9.7 + 1.0) + 0.2 * Math.sin(t / 61.0 + 4.0);
    double speed = steady * (1.0 + gustiness * gust);

    double height = Math.sin(Math.TAU * (dayTime % (long) DAY_TICKS) / DAY_TICKS);
    double sun = sunlit ? Math.clamp(height * SUN_STEEPNESS, 0.0, 1.0) * (1.0 - rain) : 0.0;
    return new WindWeather(
        speed * Math.cos(heading), speed * Math.sin(heading), sun * SUN_LIFT, FIRE_LIFT);
  }

  private static double lerp(double t, double a, double b) {
    return a + t * (b - a);
  }
}
