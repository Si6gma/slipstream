package com.si6gma.slipstream.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class FlightRecorderTest {

  private static final String OVERWORLD = "minecraft:overworld";

  private static void glide(FlightRecorder recorder, int ticks) {
    for (int i = 0; i < ticks; i++) {
      assertNull(recorder.tick(new FlightFrame(new Vec3(i, 80, 0), 0, 0), OVERWORLD));
    }
  }

  @Test
  void landingYieldsTheWholeFlight() {
    FlightRecorder recorder = new FlightRecorder();
    recorder.tick(null, OVERWORLD);
    glide(recorder, 100);
    Flight flight = recorder.tick(null, OVERWORLD);
    assertNotNull(flight);
    assertEquals(100, flight.frames().size());
    assertEquals(OVERWORLD, flight.dimension());
    assertNull(recorder.tick(null, OVERWORLD), "a flight is only handed over once");
  }

  @Test
  void aHopIsNotAFlight() {
    FlightRecorder recorder = new FlightRecorder();
    recorder.tick(null, OVERWORLD);
    glide(recorder, FlightRecorder.MIN_FRAMES - 1);
    assertNull(recorder.tick(null, OVERWORLD));
  }

  @Test
  void aTeleportEndsTheFlightWhereItHappened() {
    FlightRecorder recorder = new FlightRecorder();
    recorder.tick(null, OVERWORLD);
    glide(recorder, 100);
    Flight flight = recorder.tick(new FlightFrame(new Vec3(5000, 80, 0), 0, 0), OVERWORLD);
    assertNotNull(flight);
    assertEquals(99.0, flight.finish().position().x, 1e-9);
  }

  @Test
  void aPortalEndsTheFlightInTheDimensionItWasFlownIn() {
    FlightRecorder recorder = new FlightRecorder();
    recorder.tick(null, OVERWORLD);
    glide(recorder, 100);
    Flight flight =
        recorder.tick(new FlightFrame(Vec3.ZERO, 0, 0), "minecraft:the_nether");
    assertNotNull(flight);
    assertEquals(OVERWORLD, flight.dimension());
    assertEquals(100, flight.frames().size());
  }
}
