package com.si6gma.slipstream.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RaceClockTest {

  private static Flight flight(int ticks, IntFunction<Vec3> path) {
    List<FlightFrame> frames = new ArrayList<>();
    for (int i = 0; i < ticks; i++) frames.add(new FlightFrame(path.apply(i), 0, 0));
    return new Flight("minecraft:overworld", frames);
  }

  @Test
  void matchingTheGhostIsLevel() {
    IntFunction<Vec3> path = i -> new Vec3(i * 1.2, 100, 0);
    RaceClock clock = new RaceClock(flight(200, path));
    for (int i = 1; i < 100; i++) clock.tick(path.apply(i));
    assertEquals(0.0, clock.gapSeconds(), 1e-9);
  }

  @Test
  void aFasterRacerGainsTimeAndASlowerOneLosesIt() {
    Flight course = flight(400, i -> new Vec3(i, 100, 0));
    RaceClock fast = new RaceClock(course);
    RaceClock slow = new RaceClock(course);
    for (int i = 1; i <= 100; i++) {
      fast.tick(new Vec3(i * 1.2, 101, 2));
      slow.tick(new Vec3(i * 0.8, 99, -2));
    }
    // 100 ticks in, 20 frames up or down is exactly a second.
    assertEquals(-1.0, fast.gapSeconds(), 1e-6);
    assertEquals(1.0, slow.gapSeconds(), 1e-6);
  }

  @Test
  void aCourseThatCrossesItselfDoesNotSkipALap() {
    // Three laps of the same circle: every point is visited three times.
    IntFunction<Vec3> circle =
        i -> new Vec3(Math.cos(i * Math.TAU / 200) * 40, 100, Math.sin(i * Math.TAU / 200) * 40);
    RaceClock clock = new RaceClock(flight(601, circle));
    for (int i = 1; i <= 220; i++) clock.tick(circle.apply(i));
    assertEquals(0.0, clock.gapSeconds(), 0.01);
    assertFalse(clock.finished());
    for (int i = 221; i <= 600; i++) clock.tick(circle.apply(i));
    assertTrue(clock.finished());
  }

  @Test
  void wanderingOffPausesProgressUntilYouReturn() {
    IntFunction<Vec3> path = i -> new Vec3(i, 100, 0);
    RaceClock clock = new RaceClock(flight(300, path));
    for (int i = 1; i <= 50; i++) clock.tick(path.apply(i));
    clock.tick(new Vec3(51, 100, RaceClock.COURSE_RADIUS + 5));
    assertFalse(clock.onCourse());
    clock.tick(new Vec3(52, 100, 3));
    assertTrue(clock.onCourse());
    assertEquals(0.0, clock.gapSeconds(), 1e-6);
  }

  @Test
  void aGhostThatStoodStillDoesNotTrapTheRacer() {
    Flight course = flight(100, i -> new Vec3(i < 10 ? 0 : i - 10, 100, 0));
    RaceClock clock = new RaceClock(course);
    for (int i = 1; i <= 89; i++) clock.tick(new Vec3(i, 100, 0));
    assertTrue(clock.finished());
    assertTrue(clock.gapSeconds() < 0.0);
  }
}
