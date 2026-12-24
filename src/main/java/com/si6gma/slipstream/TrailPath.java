package com.si6gma.slipstream;

import net.minecraft.world.phys.Vec3;

/**
 * How a glider's two trails move once laid. Each starts at a wingtip and slowly winds around the
 * line midway between the two, so the pair ends up as one loose twist.
 */
public final class TrailPath {

  /** Radians per tick. Half a turn over a default wake. */
  private static final double CURL = Math.PI / 60.0;

  private TrailPath() {}

  /**
   * Where a point on a trail has got to.
   *
   * @param tip where the wingtip was when it left this point
   * @param otherTip where the other wingtip was at that moment
   * @param heading which way the glider was going, any length but zero
   * @param age ticks since then
   */
  public static Vec3 point(Vec3 tip, Vec3 otherTip, Vec3 heading, double age) {
    Vec3 centre = tip.add(otherTip).scale(0.5);
    Vec3 arm = tip.subtract(centre);
    Vec3 axis = heading.normalize();
    double angle = age * CURL;
    // Rodrigues' rotation of the arm about the heading.
    return centre
        .add(arm.scale(Math.cos(angle)))
        .add(axis.cross(arm).scale(Math.sin(angle)))
        .add(axis.scale(axis.dot(arm) * (1.0 - Math.cos(angle))));
  }
}
