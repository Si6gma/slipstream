package com.si6gma.slipstream.ghost;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * Times a racer against a recorded flight without any checkpoints.
 *
 * <p>Each tick it finds the point of the recording level with the racer. The gap is the difference
 * between when the ghost was there and now. Progress only moves forward and only looks a short way
 * ahead, so a course that crosses or doubles back on itself cannot jump the racer to a later lap.
 */
public final class RaceClock {

  /** How far ahead of the last match to look, in frames. */
  private static final int SEARCH_FRAMES = 60;

  /** Farther than this from the ghost's line is off the course, and any gap would be a guess. */
  static final double COURSE_RADIUS = 24.0;

  /** How close to the end of the recording counts as finishing, in frames. */
  private static final double FINISH_SLACK = 1.0;

  private final List<FlightFrame> course;
  private double progress;
  private int elapsed;
  private boolean onCourse = true;

  public RaceClock(Flight flight) {
    this.course = flight.frames();
  }

  /** Advances one tick with the racer at this position. */
  public void tick(Vec3 racer) {
    elapsed++;
    int first = (int) progress;
    int last = Math.min(course.size() - 1, first + SEARCH_FRAMES);
    double bestDistance = Double.MAX_VALUE;
    double best = progress;
    for (int i = first; i < last; i++) {
      Vec3 from = course.get(i).position();
      Vec3 leg = course.get(i + 1).position().subtract(from);
      double lengthSq = leg.lengthSqr();
      double along =
          lengthSq == 0.0 ? 0.0 : Math.clamp(racer.subtract(from).dot(leg) / lengthSq, 0.0, 1.0);
      double distance = racer.distanceToSqr(from.add(leg.scale(along)));
      if (distance < bestDistance && i + along >= progress) {
        bestDistance = distance;
        best = i + along;
      }
    }
    onCourse = bestDistance <= COURSE_RADIUS * COURSE_RADIUS;
    if (onCourse) progress = best;
  }

  /** Seconds behind the ghost, negative when ahead of it. */
  public double gapSeconds() {
    return (elapsed - progress) / Flight.TICKS_PER_SECOND;
  }

  public boolean onCourse() {
    return onCourse;
  }

  public boolean finished() {
    return onCourse && progress >= course.size() - 1 - FINISH_SLACK;
  }

  /** Share of the course covered, in [0, 1]. */
  public double completed() {
    return progress / (course.size() - 1);
  }

  /** Ticks since the start, which is also the frame the ghost is on. */
  public int elapsed() {
    return elapsed;
  }
}
