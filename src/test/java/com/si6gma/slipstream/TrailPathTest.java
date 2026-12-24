package com.si6gma.slipstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class TrailPathTest {

  private static final Vec3 RIGHT = new Vec3(10, 64, -2);
  private static final Vec3 LEFT = new Vec3(10, 64, -4);
  private static final Vec3 EAST = new Vec3(1.2, 0, 0);

  @Test
  void aFreshTrailIsAtTheWingtip() {
    assertTrue(TrailPath.point(RIGHT, LEFT, EAST, 0).distanceTo(RIGHT) < 1e-9);
    assertTrue(TrailPath.point(LEFT, RIGHT, EAST, 0).distanceTo(LEFT) < 1e-9);
  }

  @Test
  void trailsStayOppositeEachOtherAsTheyCurl() {
    for (int age = 0; age <= 60; age += 10) {
      Vec3 right = TrailPath.point(RIGHT, LEFT, EAST, age);
      Vec3 left = TrailPath.point(LEFT, RIGHT, EAST, age);
      assertEquals(2.0, right.distanceTo(left), 1e-9, "age " + age);
      assertTrue(right.add(left).distanceTo(RIGHT.add(LEFT)) < 1e-9, "age " + age);
    }
  }

  @Test
  void curlIsGradual() {
    double moved =
        TrailPath.point(RIGHT, LEFT, EAST, 20).distanceTo(TrailPath.point(RIGHT, LEFT, EAST, 21));
    assertTrue(moved > 0.0 && moved < 0.1, "moved " + moved);
  }
}
