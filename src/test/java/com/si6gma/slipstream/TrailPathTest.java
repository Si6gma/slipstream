package com.si6gma.slipstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class TrailPathTest {

  private static final Vec3 POS = new Vec3(10, 64, -3);
  private static final Vec3 EAST = new Vec3(1.2, 0, 0);

  @Test
  void trailsStartLevelAtEachWingtip() {
    Vec3 right = TrailPath.point(POS, EAST, 1, 0);
    Vec3 left = TrailPath.point(POS, EAST, -1, 0);
    assertEquals(right.y, left.y, 1e-9);
    assertEquals(2 * TrailPath.RADIUS, right.distanceTo(left), 1e-9);
    assertEquals(POS.z + TrailPath.RADIUS, right.z, 1e-9);
  }

  @Test
  void trailsStayOppositeEachOtherAsTheyCurl() {
    Vec3 centre = TrailPath.point(POS, EAST, 1, 0).add(TrailPath.point(POS, EAST, -1, 0));
    for (int age = 0; age <= 60; age += 10) {
      Vec3 right = TrailPath.point(POS, EAST, 1, age);
      Vec3 left = TrailPath.point(POS, EAST, -1, age);
      assertTrue(centre.distanceTo(right.add(left)) < 1e-9, "age " + age);
      assertEquals(2 * TrailPath.RADIUS, right.distanceTo(left), 1e-9);
    }
  }

  @Test
  void curlIsGradual() {
    Vec3 before = TrailPath.point(POS, EAST, 1, 20);
    assertTrue(before.distanceTo(TrailPath.point(POS, EAST, 1, 21)) < 0.1);
    assertTrue(before.y > TrailPath.point(POS, EAST, 1, 0).y);
  }

  @Test
  void aVerticalDiveStillHasWings() {
    Vec3 down = new Vec3(0, -2, 0);
    double span =
        TrailPath.point(POS, down, 1, 5).distanceTo(TrailPath.point(POS, down, -1, 5));
    assertEquals(2 * TrailPath.RADIUS, span, 1e-9);
  }
}
