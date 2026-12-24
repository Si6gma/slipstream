package com.si6gma.slipstream.ghost;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * Compact file format for flights.
 *
 * <p>Gliders move smoothly, so each coordinate is stored as how much its velocity changed since the
 * last tick. That is nearly always a tiny number, which a variable length integer holds in a byte or
 * two. Values are rounded before the differences are taken, so errors never add up along a flight.
 */
public final class FlightCodec {

  /** Twenty minutes. */
  public static final int MAX_FRAMES = 24_000;

  private static final int MAGIC = 0x534C4753; // "SLGS"
  private static final int VERSION = 1;

  private static final double POSITION_STEPS = 1024.0;
  private static final double ANGLE_STEPS = 65536.0 / 360.0;

  /** Beyond any reachable coordinate, so a damaged file cannot place a ghost at infinity. */
  private static final long MAX_POSITION = (long) (4.0e7 * POSITION_STEPS);

  private FlightCodec() {}

  public static void write(Flight flight, OutputStream target) throws IOException {
    DataOutputStream out = new DataOutputStream(target);
    out.writeInt(MAGIC);
    out.writeByte(VERSION);
    out.writeUTF(flight.dimension());
    out.writeInt(flight.frames().size());
    Track x = new Track();
    Track y = new Track();
    Track z = new Track();
    Track yaw = new Track();
    Track pitch = new Track();
    for (FlightFrame frame : flight.frames()) {
      x.write(out, Math.round(frame.position().x * POSITION_STEPS));
      y.write(out, Math.round(frame.position().y * POSITION_STEPS));
      z.write(out, Math.round(frame.position().z * POSITION_STEPS));
      yaw.write(out, Math.round(frame.yaw() * ANGLE_STEPS));
      pitch.write(out, Math.round(frame.pitch() * ANGLE_STEPS));
    }
    out.flush();
  }

  /** Reads a flight, or throws if the file is damaged, truncated or from a newer version. */
  public static Flight read(InputStream source) throws IOException {
    DataInputStream in = new DataInputStream(source);
    if (in.readInt() != MAGIC) throw new IOException("not a Slipstream flight");
    int version = in.readUnsignedByte();
    if (version != VERSION) throw new IOException("unsupported flight version " + version);
    String dimension = in.readUTF();
    int count = in.readInt();
    if (count < 2 || count > MAX_FRAMES) throw new IOException("bad frame count " + count);

    Track x = new Track();
    Track y = new Track();
    Track z = new Track();
    Track yaw = new Track();
    Track pitch = new Track();
    List<FlightFrame> frames = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      Vec3 position =
          new Vec3(readPosition(in, x), readPosition(in, y), readPosition(in, z));
      frames.add(
          new FlightFrame(
              position,
              (float) (yaw.read(in) / ANGLE_STEPS),
              (float) (pitch.read(in) / ANGLE_STEPS)));
    }
    return new Flight(dimension, frames);
  }

  private static double readPosition(DataInputStream in, Track track) throws IOException {
    long value = track.read(in);
    if (Math.abs(value) > MAX_POSITION) throw new IOException("position out of range");
    return value / POSITION_STEPS;
  }

  /** Predicts each value by assuming the last change repeats, and codes only the miss. */
  private static final class Track {
    private long last;
    private long lastDelta;

    void write(DataOutputStream out, long value) throws IOException {
      long delta = value - last;
      long miss = delta - lastDelta;
      // Zigzag, so small negatives are as short as small positives.
      long bits = (miss << 1) ^ (miss >> 63);
      while ((bits & ~0x7FL) != 0) {
        out.writeByte((int) (bits & 0x7F) | 0x80);
        bits >>>= 7;
      }
      out.writeByte((int) bits);
      advance(value, delta);
    }

    long read(DataInputStream in) throws IOException {
      long bits = 0;
      int shift = 0;
      int next;
      do {
        if (shift > 63) throw new IOException("number too long");
        next = in.readUnsignedByte();
        bits |= (long) (next & 0x7F) << shift;
        shift += 7;
      } while ((next & 0x80) != 0);
      long miss = (bits >>> 1) ^ -(bits & 1);
      long delta = lastDelta + miss;
      long value = last + delta;
      advance(value, delta);
      return value;
    }

    private void advance(long value, long delta) {
      // The first value is a position, not a velocity, so it says nothing about the next one.
      boolean first = last == 0 && lastDelta == 0;
      last = value;
      lastDelta = first ? 0 : delta;
    }
  }
}
