package com.si6gma.slipstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class WingTipsTest {

  /** Vanilla's targets for fully spread and fully folded wings, in radians. */
  private static final double SPREAD_X = Math.toRadians(20);

  private static final double SPREAD_Z = Math.toRadians(-90);
  private static final double FOLDED = Math.toRadians(15);

  private static double span(WingTips tips) {
    return tips.left().distanceTo(tips.right());
  }

  @Test
  void levelFlightSpreadsTheWingsWideAndEven() {
    // Yaw 0 looks along +z, which puts the right hand side at -x.
    WingTips tips = WingTips.of(SPREAD_X, SPREAD_Z, 0, 0, 1, 0);
    assertTrue(tips.right().x < 0 && tips.left().x > 0);
    assertEquals(-tips.right().x, tips.left().x, 1e-9);
    assertEquals(tips.right().y, tips.left().y, 1e-9);
    assertTrue(span(tips) > 2.5, "span " + span(tips));
    // Lying flat, the wings are ahead of the feet and a little above them.
    assertTrue(tips.right().z > 0.5, "forward " + tips.right().z);
    assertTrue(tips.right().y > 0.2 && tips.right().y < 0.8, "up " + tips.right().y);
  }

  @Test
  void divingFoldsTheTipsIn() {
    WingTips level = WingTips.of(SPREAD_X, SPREAD_Z, 0, 0, 1, 0);
    WingTips half = WingTips.of(SPREAD_X, SPREAD_Z / 2, 45, 0, 1, 0);
    WingTips folded = WingTips.of(FOLDED, -FOLDED, 90, 0, 1, 0);
    assertTrue(span(half) < span(level));
    assertTrue(span(folded) < span(half));
    assertTrue(span(folded) < 1.0, "span " + span(folded));
  }

  @Test
  void theTipsTurnWithTheBody() {
    // Yaw -90 looks along +x, so the right hand side is +z.
    WingTips tips = WingTips.of(SPREAD_X, SPREAD_Z, 0, -90, 1, 0);
    assertTrue(tips.right().x > 0.5);
    assertTrue(tips.right().z > 0 && tips.left().z < 0);
  }

  @Test
  void turningBanksTheTipsIntoTheTurn() {
    // Moving along +z while already looking a little toward -x, which is to the right.
    double roll = WingTips.roll(new Vec3(0, 0, 1.2), new Vec3(-0.5, 0, 0.87));
    assertEquals(Math.toRadians(30), Math.abs(roll), 0.01);
    WingTips tips = WingTips.of(SPREAD_X, SPREAD_Z, 0, 0, 1, roll);
    assertTrue(tips.right().y < tips.left().y, "the inside wing should drop");
    assertEquals(span(WingTips.of(SPREAD_X, SPREAD_Z, 0, 0, 1, 0)), span(tips), 1e-9);
  }

  @Test
  void flyingWhereYouLookDoesNotBank() {
    assertEquals(0.0, WingTips.roll(new Vec3(1, -0.4, 0), new Vec3(0.9, 0.2, 0)), 1e-9);
    assertEquals(0.0, WingTips.roll(new Vec3(0, -1, 0), new Vec3(1, 0, 0)), 1e-9);
  }

  @Test
  void upsideDownPitchesStayFinite() {
    for (int pitch = -90; pitch <= 90; pitch += 30) {
      WingTips tips = WingTips.of(SPREAD_X, SPREAD_Z, pitch, 37, 0.5, 0);
      assertTrue(Double.isFinite(span(tips)));
    }
  }
}
