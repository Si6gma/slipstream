package com.si6gma.slipstream.client;

import com.si6gma.slipstream.ModParticles;
import com.si6gma.slipstream.wind.Wind;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Makes the wind visible: leaning rain, and wisps where the air is rising or sinking. */
public final class WindVisuals {

  /** Blocks per tick that rain falls, near enough. */
  private static final double RAIN_SPEED = 0.8;

  private static final double MAX_LEAN = 0.6;

  /** Share of the way to the right lean covered each tick, which irons out the gusts. */
  private static final double LEAN_RATE = 0.05;

  /** Places looked at each tick for somewhere to put a wisp. */
  private static final int TRIES = 5;

  /** Wisps keep this far off, so they never cross your face. */
  private static final double NEAREST = 12.0;

  private static final double FARTHEST = 44.0;

  /** Rising or sinking this fast is worth pointing out, and this fast always is. */
  private static final double FAINT_LIFT = 0.08;

  private static final double STRONG_LIFT = 0.35;

  private static float rainLeanX;
  private static float rainLeanZ;

  private WindVisuals() {}

  /** Blocks sideways per block of fall. */
  public static float rainLeanX() {
    return rainLeanX;
  }

  public static float rainLeanZ() {
    return rainLeanZ;
  }

  static void tick(ClientLevel level, LocalPlayer player, RandomSource random, boolean wisps) {
    Vec3 wind = Wind.velocityAt(player.getEyePosition());
    rainLeanX = lean(rainLeanX, wind.x);
    rainLeanZ = lean(rainLeanZ, wind.z);
    if (wisps && Wind.isBlowing() && player.isFallFlying()) drawWisps(level, player, random);
  }

  private static float lean(float current, double wind) {
    double target = Math.clamp(wind / RAIN_SPEED, -MAX_LEAN, MAX_LEAN);
    return (float) (current + (target - current) * LEAN_RATE);
  }

  private static void drawWisps(ClientLevel level, LocalPlayer player, RandomSource random) {
    for (int i = 0; i < TRIES; i++) {
      double angle = random.nextDouble() * Math.TAU;
      double distance = NEAREST + (FARTHEST - NEAREST) * random.nextDouble();
      // Where you will be by the time it has been noticed.
      Vec3 at =
          player
              .position()
              .add(player.getDeltaMovement().scale(10.0))
              .add(
                  Math.cos(angle) * distance,
                  (random.nextDouble() - 0.5) * distance,
                  Math.sin(angle) * distance);
      Vec3 wind = Wind.velocityAt(at);
      double worth = (Math.abs(wind.y) - FAINT_LIFT) / (STRONG_LIFT - FAINT_LIFT);
      if (random.nextDouble() >= worth) continue;
      level.addParticle(
          ModParticles.windWisp(), true, true, at.x, at.y, at.z, wind.x, wind.y, wind.z);
    }
  }
}
