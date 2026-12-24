package com.si6gma.slipstream;

import net.minecraft.world.phys.Vec3;

/**
 * Where a glider's two trails run. Each leaves a wingtip and slowly winds around the flight path as
 * it ages, so the pair starts out as wide as the wings and ends up as one loose twist.
 */
public final class TrailPath {

  /** Blocks from the flight path to each wingtip. */
  public static final double RADIUS = 0.85;

  /** How far above a glider's position its wingtips are. */
  private static final double WING_HEIGHT = 0.6;

  /** Radians per tick. Half a turn over a default wake. */
  private static final double CURL = Math.PI / 60.0;

  private static final Vec3 UP = new Vec3(0, 1, 0);

  private TrailPath() {}

  /**
   * A point on one trail.
   *
   * @param position where the glider was when it left this point
   * @param heading which way it was going, any length
   * @param side 1 for the right wing, -1 for the left
   * @param age ticks since then
   */
  public static Vec3 point(Vec3 position, Vec3 heading, int side, double age) {
    Vec3 right = heading.cross(UP);
    // Straight up or down leaves no right hand side, so any will do.
    right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
    Vec3 above = right.cross(heading).normalize();
    double angle = Math.max(0.0, age) * CURL;
    return position
        .add(0, WING_HEIGHT, 0)
        .add(right.scale(Math.cos(angle) * RADIUS * side))
        .add(above.scale(Math.sin(angle) * RADIUS * side));
  }
}
