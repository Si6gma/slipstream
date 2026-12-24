package com.si6gma.slipstream.wind;

import static com.si6gma.slipstream.wind.WindGrid.CELL;
import static com.si6gma.slipstream.wind.WindGrid.WIDE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.function.DoubleBinaryOperator;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class WindSolverTest {

  private static final WindGrid GRID = new WindGrid(-96, 40, -96);
  private static final WindWeather EAST = new WindWeather(1.0, 0.0, 0.0, 0.0);
  private static final WindWeather SOUTH = new WindWeather(0.0, 1.0, 0.0, 0.0);
  private static final WindWeather SUN = new WindWeather(0.0, 0.0, 1.0, 0.0);

  private static double[] columns(DoubleBinaryOperator at) {
    double[] out = new double[WIDE * WIDE];
    for (int k = 0; k < WIDE; k++) {
      for (int i = 0; i < WIDE; i++) {
        out[WindGrid.column(i, k)] =
            at.applyAsDouble(GRID.minX() + (i + 0.5) * CELL, GRID.minZ() + (k + 0.5) * CELL);
      }
    }
    return out;
  }

  private static Terrain land(DoubleBinaryOperator height) {
    return new Terrain(GRID, columns(height), columns((x, z) -> 0), columns((x, z) -> 0));
  }

  /** A north to south ridge, 40 blocks high, along x = 0. */
  private static double ridge(double x, double z) {
    return 64 + 40 * Math.exp(-(x * x) / (24.0 * 24.0));
  }

  @Test
  void overFlatGroundTheWindIsLevel() {
    WindField field = WindSolver.solve(land((x, z) -> 64));
    for (double x = -80; x <= 80; x += 20) {
      Vec3 wind = field.velocityAt(x, 90, 10, EAST);
      assertEquals(0.0, wind.y, 0.01);
      assertEquals(0.0, wind.z, 0.01);
      assertTrue(wind.x > 0.5);
    }
  }

  @Test
  void aRidgeLiftsAirOnTheWindwardSideAndDropsItBehind() {
    WindField field = WindSolver.solve(land(WindSolverTest::ridge));
    double windward = field.velocityAt(-20, 100, 0, EAST).y;
    double lee = field.velocityAt(20, 100, 0, EAST).y;
    assertTrue(windward > 0.3, "windward " + windward);
    assertTrue(lee < -0.3, "lee " + lee);
    double crest = field.velocityAt(0, 112, 0, EAST).x;
    double upwind = field.velocityAt(-85, 112, 0, EAST).x;
    assertTrue(crest > upwind * 1.1, crest + " over the crest, " + upwind + " before it");
  }

  @Test
  void windAlongTheRidgeIsNotLifted() {
    WindField field = WindSolver.solve(land(WindSolverTest::ridge));
    assertEquals(0.0, field.velocityAt(-20, 100, 0, SOUTH).y, 0.03);
  }

  @Test
  void aGapInARidgeFunnelsTheWind() {
    DoubleBinaryOperator wall = (x, z) -> Math.abs(x) < 10 && Math.abs(z) > 12 ? 120 : 64;
    WindField open = WindSolver.solve(land((x, z) -> 64));
    WindField gap = WindSolver.solve(land(wall));
    double before = open.velocityAt(0, 90, 0, EAST).x;
    double through = gap.velocityAt(0, 90, 0, EAST).x;
    assertTrue(through > before * 1.2, before + " became " + through);
  }

  @Test
  void hotGroundRaisesAColumnAndTheAirAroundItSinks() {
    Terrain hot =
        new Terrain(
            GRID,
            columns((x, z) -> 64),
            columns((x, z) -> Math.exp(-(x * x + z * z) / (16.0 * 16.0))),
            columns((x, z) -> 0));
    WindField field = WindSolver.solve(hot);
    double core = field.velocityAt(0, 95, 0, SUN).y;
    double beside = field.velocityAt(40, 95, 0, SUN).y;
    assertTrue(core > 0.3, "core " + core);
    assertTrue(beside < 0.0, "beside " + beside);
    // Air is drawn in at the foot to replace what rose.
    assertTrue(field.velocityAt(20, 70, 0, SUN).x < 0.0);
  }

  @Test
  void airIsNeverMadeOrLostEvenOverRoughGround() {
    Random random = new Random(3);
    double[] height = columns((x, z) -> 50 + random.nextDouble() * 90);
    Terrain rough =
        new Terrain(GRID, height, columns((x, z) -> random.nextDouble()), columns((x, z) -> 0));
    WindField field = WindSolver.solve(rough);
    float worst = WindSolver.worstImbalance(rough, field.east());
    assertTrue(worst < 0.02f, "imbalance " + worst);
    assertTrue(WindSolver.worstImbalance(rough, field.sun()) < 0.02f);
  }

  @Test
  void theWindStaysFiniteAndSaneOverCliffs() {
    WindField field = WindSolver.solve(land((x, z) -> x > 0 ? 150 : 20));
    for (double x = -95; x < 95; x += 3) {
      for (double y = 21; y < 165; y += 3) {
        double speed = field.velocityAt(x, y, 5, EAST).length();
        assertTrue(speed < 6.0, speed + " at " + x + ", " + y);
      }
    }
  }

  @Test
  void aBlastIsTamedAndABreezeIsNot() {
    assertTrue(Wind.felt(new Vec3(0, 50, 0)).y < 0.71);
    assertEquals(0.1, Wind.felt(new Vec3(0.1, 0, 0)).x, 0.002);
  }

  @Test
  void anyWindIsAMixOfTheSolvedOnes() {
    WindField field = WindSolver.solve(land(WindSolverTest::ridge));
    Vec3 mixed = field.velocityAt(-20, 100, 5, new WindWeather(0.3, -0.2, 0, 0));
    Vec3 parts =
        field
            .velocityAt(-20, 100, 5, EAST)
            .scale(0.3)
            .add(field.velocityAt(-20, 100, 5, SOUTH).scale(-0.2));
    assertTrue(mixed.distanceTo(parts) < 1e-9);
  }

  @Test
  void itIsStillUnderground() {
    WindField field = WindSolver.solve(land(WindSolverTest::ridge));
    assertEquals(Vec3.ZERO, field.velocityAt(0, 70, 0, EAST));
  }

  @Test
  void neighbouringBoxesAgreeWhereTheyOverlap() {
    WindField here = WindSolver.solve(land(WindSolverTest::ridge));
    WindGrid moved = new WindGrid(GRID.minX() + 32, GRID.minY(), GRID.minZ());
    double[] height = new double[WIDE * WIDE];
    for (int k = 0; k < WIDE; k++) {
      for (int i = 0; i < WIDE; i++) {
        height[WindGrid.column(i, k)] = ridge(moved.minX() + (i + 0.5) * CELL, 0);
      }
    }
    double[] cold = new double[WIDE * WIDE];
    WindField there = WindSolver.solve(new Terrain(moved, height, cold, cold));
    Vec3 a = here.velocityAt(-16, 100, 0, EAST);
    Vec3 b = there.velocityAt(-16, 100, 0, EAST);
    assertTrue(a.distanceTo(b) < 0.12, a + " against " + b);
  }
}
