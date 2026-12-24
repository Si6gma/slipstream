package com.si6gma.slipstream.wind;

import com.si6gma.slipstream.Slipstream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The wind around the player. Reads the ground on the client thread, solves in the background and
 * eases each new answer in, so nothing ever jumps.
 */
public final class Wind {

  /** Solve again once the player is this share of the way to the edge of the box. */
  private static final double RECENTRE_AT = 0.33;

  /** Solve again this often regardless, since players dig and build and chunks load. */
  private static final int REFRESH_TICKS = 200;

  private static final int EASE_TICKS = 30;

  /**
   * How much stronger rising and sinking air is than it would really be. An elytra sinks several
   * times faster than a glider or an eagle, so honest lift would never hold one up.
   */
  private static final double LIFT = 2.0;

  /** Blocks per tick the wind closes in on but never passes, however sheer the cliff. */
  private static final double STRONGEST = 0.7;

  @Nullable private static WindField previous;
  @Nullable private static WindField current;
  @Nullable private static CompletableFuture<WindField> solving;
  @Nullable private static Level level;
  private static WindWeather weather = new WindWeather(0.0, 0.0, 0.0, 0.0);
  private static int age;

  private Wind() {}

  /** Call once a tick on the client thread. */
  public static void tick(Level world, Vec3 centre) {
    if (world != level) {
      clear();
      level = world;
    }
    // The Nether has a roof, so its weather never gets going.
    if (world.dimensionType().hasCeiling()) return;

    weather =
        WindWeather.at(
            world.getGameTime(),
            world.getDefaultClockTime(),
            world.getRainLevel(1.0f),
            world.getThunderLevel(1.0f),
            !world.dimensionType().hasFixedTime());
    age++;
    if (solving != null) {
      if (solving.isDone()) finish();
      return;
    }
    boolean stale =
        current == null
            || age >= REFRESH_TICKS
            || (age >= EASE_TICKS
                && current.grid().eccentricity(centre.x, centre.y, centre.z) > RECENTRE_AT);
    if (stale) {
      Terrain terrain =
          TerrainReader.read(world, WindGrid.around(centre.x, centre.y, centre.z));
      solving = CompletableFuture.supplyAsync(() -> WindSolver.solve(terrain), Util.backgroundExecutor());
    }
  }

  private static void finish() {
    CompletableFuture<WindField> done = solving;
    solving = null;
    age = 0;
    try {
      WindField solved = done.join();
      previous = current;
      current = solved;
    } catch (CompletionException e) {
      Slipstream.LOGGER.error("Could not work out the wind", e);
    }
  }

  public static void clear() {
    previous = null;
    current = null;
    solving = null;
    level = null;
    age = 0;
  }

  public static boolean isBlowing() {
    return current != null;
  }

  /** Air velocity in blocks per tick. */
  public static Vec3 velocityAt(double x, double y, double z) {
    if (current == null) return Vec3.ZERO;
    Vec3 now = current.velocityAt(x, y, z, weather);
    double eased = Math.min(1.0, (double) age / EASE_TICKS);
    if (eased >= 1.0) return felt(now);
    // The first answer eases in from still air.
    Vec3 before = previous == null ? Vec3.ZERO : previous.velocityAt(x, y, z, weather);
    return felt(before.lerp(now, eased));
  }

  /** Scales the lift to suit an elytra, and tames a blast. */
  static Vec3 felt(Vec3 air) {
    Vec3 wind = new Vec3(air.x, air.y * LIFT, air.z);
    return wind.scale(1.0 / Math.sqrt(1.0 + wind.lengthSqr() / (STRONGEST * STRONGEST)));
  }

  public static Vec3 velocityAt(Vec3 position) {
    return velocityAt(position.x, position.y, position.z);
  }
}
