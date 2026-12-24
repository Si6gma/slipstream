package com.si6gma.slipstream.wind;

import static com.si6gma.slipstream.wind.WindGrid.CELL;
import static com.si6gma.slipstream.wind.WindGrid.WIDE;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleBinaryOperator;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Flies a simulated elytra through solved wind, to prove the lift is enough to stay up on. */
class SoaringTest {

  private static Vec3 look(double yaw, double pitch) {
    double y = Math.toRadians(yaw);
    double p = Math.toRadians(pitch);
    return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
  }

  /** Vanilla's elytra flight, LivingEntity.updateFallFlyingMovement. */
  static Vec3 glide(Vec3 v, double yaw, double pitch) {
    Vec3 look = look(yaw, pitch);
    double p = Math.toRadians(pitch);
    double flat = Math.hypot(look.x, look.z);
    double speed = v.horizontalDistance();
    double lift = Math.cos(p) * Math.cos(p);
    v = v.add(0.0, 0.08 * (-1.0 + lift * 0.75), 0.0);
    if (v.y < 0.0 && flat > 0.0) {
      double d = v.y * -0.1 * lift;
      v = v.add(look.x * d / flat, d, look.z * d / flat);
    }
    if (p < 0.0 && flat > 0.0) {
      double d = speed * -Math.sin(p) * 0.04;
      v = v.add(-look.x * d / flat, d * 3.2, -look.z * d / flat);
    }
    if (flat > 0.0) {
      v =
          v.add(
              (look.x / flat * speed - v.x) * 0.1, 0.0, (look.z / flat * speed - v.z) * 0.1);
    }
    return v.multiply(0.99, 0.98, 0.99);
  }

  /** One tick as the game flies it: vanilla's glide, worked out relative to the wind. */
  private static Vec3 fly(Vec3 v, double yaw, double pitch, Vec3 wind) {
    return glide(v.subtract(wind), yaw, pitch).add(wind);
  }

  /** Flies for a while, always choosing the gentle turn that will leave it highest. */
  private static double heightAfter(
      int ticks,
      int foresight,
      Vec3 start,
      WindField field,
      WindWeather weather,
      DoubleBinaryOperator ground) {
    Vec3 at = start;
    Vec3 v = new Vec3(0, 0, 1.2);
    double yaw = 0.0;
    double turn = 0.0;
    for (int t = 0; t < ticks; t++) {
      if (t % 10 == 0) {
        double best = Double.NEGATIVE_INFINITY;
        for (double tryTurn = -4.0; tryTurn <= 4.0; tryTurn += 1.0) {
          Vec3 p = at;
          Vec3 pv = v;
          for (int ahead = 1; ahead <= foresight; ahead++) {
            pv = fly(pv, yaw + tryTurn * ahead, -2.0, wind(field, p, weather));
            p = p.add(pv);
          }
          if (p.y > best) {
            best = p.y;
            turn = tryTurn;
          }
        }
      }
      yaw += turn;
      v = fly(v, yaw, -2.0, wind(field, at, weather));
      at = at.add(v);
      if (at.y <= ground.applyAsDouble(at.x, at.z)) return at.y - start.y;
    }
    return at.y - start.y;
  }

  private static Vec3 wind(WindField field, Vec3 at, WindWeather weather) {
    return Wind.felt(field.velocityAt(at.x, at.y, at.z, weather));
  }

  private static WindField land(DoubleBinaryOperator height, DoubleBinaryOperator heat) {
    WindGrid grid = new WindGrid(-96, 40, -96);
    double[] heights = new double[WIDE * WIDE];
    double[] heats = new double[WIDE * WIDE];
    for (int k = 0; k < WIDE; k++) {
      for (int i = 0; i < WIDE; i++) {
        double x = grid.minX() + (i + 0.5) * CELL;
        double z = grid.minZ() + (k + 0.5) * CELL;
        heights[WindGrid.column(i, k)] = height.applyAsDouble(x, z);
        heats[WindGrid.column(i, k)] = heat.applyAsDouble(x, z);
      }
    }
    return WindSolver.solve(new Terrain(grid, heights, heats, new double[WIDE * WIDE]));
  }

  private static final WindWeather CLEAR_NOON = WindWeather.at(0, 6000, 0, 0, true);
  private static final WindWeather CLEAR_NIGHT = WindWeather.at(0, 18000, 0, 0, true);

  private static final DoubleBinaryOperator FLAT = (x, z) -> 64;
  private static final double GRASS = 0.6;

  /** Thirty seconds, long enough to lose about 26 blocks in still air. */
  private static final int FLIGHT = 600;

  private static WindField meadow() {
    return land(FLAT, (x, z) -> GRASS * Math.exp(-(x * x + z * z) / (32.0 * 32.0)));
  }

  @Test
  void stillAirAlwaysBringsYouDown() {
    WindField field = land(FLAT, (x, z) -> 0);
    assertTrue(heightAfter(FLIGHT, 160, new Vec3(0, 95, 0), field, CLEAR_NOON, FLAT) < -20);
  }

  @Test
  void aThermalOverGrassCarriesYouUpWithoutRockets() {
    double gained = heightAfter(FLIGHT, 160, new Vec3(0, 95, 0), meadow(), CLEAR_NOON, FLAT);
    assertTrue(gained > 20, "gained " + gained);
  }

  @Test
  void thatThermalIsGoneAtNight() {
    double gained = heightAfter(FLIGHT, 160, new Vec3(0, 95, 0), meadow(), CLEAR_NIGHT, FLAT);
    assertTrue(gained < -20, "gained " + gained);
  }

  @Test
  void aBroadRidgeCarriesYouEvenAtNight() {
    double speed = Math.hypot(CLEAR_NIGHT.east(), CLEAR_NIGHT.south());
    double x = CLEAR_NIGHT.east() / speed;
    double z = CLEAR_NIGHT.south() / speed;
    // Square on to the wind, 30 blocks high.
    DoubleBinaryOperator ridge =
        (px, pz) -> 64 + 30 * Math.exp(-Math.pow((px * x + pz * z) / 30.0, 2));
    Vec3 windward = new Vec3(-30 * x, 104, -30 * z);
    double gained =
        heightAfter(FLIGHT, 80, windward, land(ridge, (a, b) -> 0), CLEAR_NIGHT, ridge);
    assertTrue(gained > 10, "gained " + gained);
  }
}
