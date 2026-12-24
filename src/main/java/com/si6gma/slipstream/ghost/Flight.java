package com.si6gma.slipstream.ghost;

import java.util.List;

/**
 * A recorded glide, one frame per tick.
 *
 * @param dimension id of the dimension it was flown in
 * @param frames at least two frames, oldest first
 */
public record Flight(String dimension, List<FlightFrame> frames) {

  public static final double TICKS_PER_SECOND = 20.0;

  public Flight {
    if (frames.size() < 2) throw new IllegalArgumentException("a flight needs two frames");
    frames = List.copyOf(frames);
  }

  public FlightFrame start() {
    return frames.get(0);
  }

  public FlightFrame finish() {
    return frames.get(frames.size() - 1);
  }

  public double seconds() {
    return (frames.size() - 1) / TICKS_PER_SECOND;
  }
}
