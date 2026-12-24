package com.si6gma.slipstream.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class FlightCodecTest {

  private static Flight swooping(int ticks, Vec3 start) {
    List<FlightFrame> frames = new ArrayList<>();
    Vec3 at = start;
    for (int i = 0; i < ticks; i++) {
      double heading = 0.8 * Math.sin(i * 0.02);
      frames.add(
          new FlightFrame(
              at, (float) Math.toDegrees(heading), (float) (12.0 * Math.sin(i * 0.05))));
      at =
          at.add(1.4 * Math.sin(heading), 0.4 * Math.cos(i * 0.05), 1.4 * Math.cos(heading));
    }
    return new Flight("minecraft:overworld", frames);
  }

  private static byte[] encode(Flight flight) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    FlightCodec.write(flight, out);
    return out.toByteArray();
  }

  private static Flight decode(byte[] bytes) throws IOException {
    return FlightCodec.read(new ByteArrayInputStream(bytes));
  }

  private static void assertSameFlight(Flight expected, Flight actual) {
    assertEquals(expected.dimension(), actual.dimension());
    assertEquals(expected.frames().size(), actual.frames().size());
    for (int i = 0; i < expected.frames().size(); i++) {
      FlightFrame a = expected.frames().get(i);
      FlightFrame b = actual.frames().get(i);
      assertTrue(a.position().distanceTo(b.position()) < 0.001, "position at frame " + i);
      assertEquals(a.yaw(), b.yaw(), 0.01, "yaw at frame " + i);
      assertEquals(a.pitch(), b.pitch(), 0.01, "pitch at frame " + i);
    }
  }

  @Test
  void aLongFlightSurvivesWithoutDrifting() throws IOException {
    Flight flight = swooping(FlightCodec.MAX_FRAMES, new Vec3(-120.3, 180.7, 64.1));
    assertSameFlight(flight, decode(encode(flight)));
  }

  @Test
  void theFarLandsAndTeleportsSurvive() throws IOException {
    Vec3 far = new Vec3(29_999_983.4, -63.9, -29_999_990.2);
    Flight flight =
        new Flight(
            "minecraft:the_end",
            List.of(
                new FlightFrame(Vec3.ZERO, 0, 0),
                new FlightFrame(far, -1234.5f, 90),
                new FlightFrame(far.scale(-1.0), 1234.5f, -90),
                new FlightFrame(Vec3.ZERO, 0, 0)));
    assertSameFlight(flight, decode(encode(flight)));
  }

  @Test
  void aMinuteOfFlightIsSmall() throws IOException {
    int ticks = 1200;
    int size = encode(swooping(ticks, new Vec3(0, 100, 0))).length;
    // Raw doubles and floats would take 32 bytes a tick.
    assertTrue(size < ticks * 8, "took " + (double) size / ticks + " bytes a tick");
  }

  @Test
  void damagedFilesAreRefusedRatherThanCrashing() throws IOException {
    byte[] good = encode(swooping(80, new Vec3(5, 90, 5)));
    assertThrows(IOException.class, () -> decode(new byte[0]));
    assertThrows(IOException.class, () -> decode(Arrays.copyOf(good, good.length / 2)));
    byte[] foreign = good.clone();
    foreign[0] ^= 1;
    assertThrows(IOException.class, () -> decode(foreign));

    // Any random damage must either decode to something finite or say it cannot.
    Random random = new Random(7);
    for (int trial = 0; trial < 3000; trial++) {
      byte[] bad = good.clone();
      for (int hits = 0; hits < 4; hits++) {
        bad[random.nextInt(bad.length)] = (byte) random.nextInt();
      }
      try {
        for (FlightFrame frame : decode(bad).frames()) {
          assertTrue(frame.position().length() < 1.0e8);
        }
      } catch (IOException expected) {
        // Refused, which is the other acceptable outcome.
      }
    }
  }
}
