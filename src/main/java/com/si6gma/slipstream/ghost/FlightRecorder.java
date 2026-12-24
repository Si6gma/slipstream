package com.si6gma.slipstream.ghost;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Turns a stream of ticks into finished flights. Feed it every tick, gliding or not. */
public final class FlightRecorder {

  /** Shorter hops are not worth racing, and would overwrite the flight you meant to keep. */
  static final int MIN_FRAMES = 60;

  /** No glider covers this in a tick, so it was a teleport, and the flight ended before it. */
  private static final double TELEPORT_BLOCKS = 16.0;

  private final List<FlightFrame> frames = new ArrayList<>();
  private String dimension = "";

  /**
   * Records one tick.
   *
   * @param frame the glider's state, or null when not gliding
   * @return the flight that just ended, or null if none did or it was too short to keep
   */
  @Nullable
  public Flight tick(@Nullable FlightFrame frame, String currentDimension) {
    boolean ended = frame == null || !currentDimension.equals(dimension) || teleported(frame);
    Flight finished = null;
    if (ended) {
      if (frames.size() >= MIN_FRAMES) finished = new Flight(dimension, frames);
      frames.clear();
      dimension = currentDimension;
    }
    // Past the cap the start of the flight is what matters, so stop adding rather than sliding.
    if (frame != null && frames.size() < FlightCodec.MAX_FRAMES) frames.add(frame);
    return finished;
  }

  private boolean teleported(FlightFrame frame) {
    if (frames.isEmpty()) return false;
    Vec3 last = frames.get(frames.size() - 1).position();
    return last.distanceToSqr(frame.position()) > TELEPORT_BLOCKS * TELEPORT_BLOCKS;
  }

  public void reset() {
    frames.clear();
  }
}
