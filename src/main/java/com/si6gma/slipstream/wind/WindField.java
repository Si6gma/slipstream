package com.si6gma.slipstream.wind;

import static com.si6gma.slipstream.wind.WindGrid.CELL;
import static com.si6gma.slipstream.wind.WindGrid.TALL;
import static com.si6gma.slipstream.wind.WindGrid.WIDE;

import net.minecraft.world.phys.Vec3;

/**
 * The solved air around one stretch of terrain.
 *
 * <p>Airflow like this adds up: the answer for a wind from the south west is a mix of the answers for
 * south and west. So one solve holds for every direction, gust and time of day, and the weather only
 * decides the mix.
 */
public final class WindField {

  private final Terrain terrain;
  private final WindSolver.Flow east;
  private final WindSolver.Flow south;
  private final WindSolver.Flow sun;
  private final WindSolver.Flow fire;

  WindField(
      Terrain terrain,
      WindSolver.Flow east,
      WindSolver.Flow south,
      WindSolver.Flow sun,
      WindSolver.Flow fire) {
    this.terrain = terrain;
    this.east = east;
    this.south = south;
    this.sun = sun;
    this.fire = fire;
  }

  public WindGrid grid() {
    return terrain.grid();
  }

  WindSolver.Flow east() {
    return east;
  }

  WindSolver.Flow sun() {
    return sun;
  }

  /** Air velocity in blocks per tick. Beyond the box, that of its nearest edge. */
  public Vec3 velocityAt(double x, double y, double z, WindWeather weather) {
    WindGrid grid = terrain.grid();
    // In cells from the corner of the box.
    double cx = Math.clamp((x - grid.minX()) / CELL, 0.0, WIDE);
    double cy = Math.clamp((y - grid.minY()) / CELL, 0.0, TALL);
    double cz = Math.clamp((z - grid.minZ()) / CELL, 0.0, WIDE);

    int column =
        WindGrid.column(Math.min((int) cx, WIDE - 1), Math.min((int) cz, WIDE - 1));
    // Under a roof or down a cave.
    if (y < terrain.height()[column] - CELL) return Vec3.ZERO;

    return new Vec3(
        mix(weather, 0, cx, cy - 0.5, cz - 0.5),
        mix(weather, 1, cx - 0.5, cy, cz - 0.5),
        mix(weather, 2, cx - 0.5, cy - 0.5, cz));
  }

  private double mix(WindWeather weather, int axis, double x, double y, double z) {
    double total = 0.0;
    if (weather.east() != 0.0) total += weather.east() * smooth(east, axis, x, y, z);
    if (weather.south() != 0.0) total += weather.south() * smooth(south, axis, x, y, z);
    if (weather.sun() != 0.0) total += weather.sun() * smooth(sun, axis, x, y, z);
    if (weather.fire() != 0.0) total += weather.fire() * smooth(fire, axis, x, y, z);
    return total;
  }

  /** Blends the eight faces around a point, given in units of faces along each axis. */
  private static double smooth(WindSolver.Flow flow, int axis, double x, double y, double z) {
    int nx = axis == 0 ? WIDE + 1 : WIDE;
    int ny = axis == 1 ? TALL + 1 : TALL;
    int nz = axis == 2 ? WIDE + 1 : WIDE;
    float[] values = axis == 0 ? flow.x() : axis == 1 ? flow.y() : flow.z();
    x = Math.clamp(x, 0.0, nx - 1.0);
    y = Math.clamp(y, 0.0, ny - 1.0);
    z = Math.clamp(z, 0.0, nz - 1.0);
    int i = Math.min((int) x, nx - 2);
    int j = Math.min((int) y, ny - 2);
    int k = Math.min((int) z, nz - 2);
    double fx = x - i;
    double fy = y - j;
    double fz = z - k;
    int at = (k * ny + j) * nx + i;
    int above = at + nx;
    int beyond = at + nx * ny;
    int both = beyond + nx;
    double near =
        lerp(fy, lerp(fx, values[at], values[at + 1]), lerp(fx, values[above], values[above + 1]));
    double far =
        lerp(
            fy,
            lerp(fx, values[beyond], values[beyond + 1]),
            lerp(fx, values[both], values[both + 1]));
    return lerp(fz, near, far);
  }

  private static double lerp(double t, double a, double b) {
    return a + t * (b - a);
  }
}
