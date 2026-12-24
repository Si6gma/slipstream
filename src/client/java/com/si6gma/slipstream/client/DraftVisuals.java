package com.si6gma.slipstream.client;

import com.si6gma.slipstream.ModParticles;
import com.si6gma.slipstream.SlipstreamConfig;
import com.si6gma.slipstream.client.particle.TrailParticle;
import com.si6gma.slipstream.draft.DraftQuery;
import com.si6gma.slipstream.draft.WakeSample;
import com.si6gma.slipstream.draft.WakeTrail;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Draws glider trails and the feedback for riding one. Purely visual; applies no force. */
final class DraftVisuals {

  private static final RandomSource RANDOM = RandomSource.create();
  private static final Vec3 UP = new Vec3(0, 1, 0);

  /** Blocks above a glider's position that its wings, and so its trails, are. */
  private static final double RING_LIFT = 0.5;

  /** Samples between hoops on a ridden wake. */
  private static final int RING_SPACING = 8;

  /** Share of a wake's life over which hoops are drawn, so they stop before the draft does. */
  private static final double RING_MAX_AGE = 0.8;

  private static final int MAX_SPEED_LINES = 2;

  /** Speed lines stay this far from the line of sight, so they frame the view, not fill it. */
  private static final double SPEED_LINE_INNER = 0.9;

  private static final double SPEED_LINE_SPREAD = 1.3;

  /** Chance per tick of a gust line at full ground effect. */
  private static final double SKIM_WIND_PER_TICK = 0.35;

  /** Off centre distance worth pointing out. */
  private static final double OFF_CENTRE_BLOCKS = 0.4;

  private DraftVisuals() {}

  /**
   * Adds a piece to each of the two trails behind a glider, for the stretch it just flew. This is the wake others
   * can ride, so it lasts exactly as long as the wake does.
   */
  static void drawTrails(Player glider, int lifetime) {
    Minecraft client = Minecraft.getInstance();
    // Going straight to the engine is what allows a lifetime per wake, but it also skips the check
    // that honours the player's particle setting.
    if (client.options.particles().get() == ParticleStatus.MINIMAL) return;
    for (boolean rightWing : new boolean[] {true, false}) {
      var particle =
          client.particleEngine.createParticle(
              ModParticles.wakeTrail(), glider.getX(), glider.getY(), glider.getZ(), 0, 0, 0);
      if (particle instanceof TrailParticle trail) trail.lay(glider, rightWing, lifetime);
    }
  }

  /** Hoops along the ridden wake, stepping toward the leader so they lead the eye that way. */
  static void drawRings(
      ClientLevel level, SlipstreamConfig cfg, WakeTrail trail, int now) {
    int interval = Math.max(1, cfg.wakeSampleIntervalTicks);
    if (now % interval != 0) return;
    int step = now / interval;
    for (int i = 0; i + 1 < trail.size(); i++) {
      WakeSample sample = trail.sampleAt(i);
      if (now - sample.tick() > cfg.wakeLifetimeTicks * RING_MAX_AGE) return;
      if (Math.floorMod(Math.floorDiv(sample.tick(), interval) - step / 2, RING_SPACING) != 0) {
        continue;
      }
      Vec3 at = sample.position().add(0, RING_LIFT, 0);
      Vec3 heading = sample.position().subtract(trail.sampleAt(i + 1).position());
      if (heading.lengthSqr() < 1.0e-6) continue;
      level.addParticle(
          ModParticles.wakeRing(), at.x, at.y, at.z, heading.x, heading.y, heading.z);
    }
  }

  /**
   * Feedback on how hard the local player is drafting. Speed lines rush past at a density set by
   * draft strength, and when off the centre line another points toward it, so the correction
   * to make is obvious rather than guessed.
   */
  static void drawDraftStrength(ClientLevel level, LocalPlayer local, DraftQuery query) {
    Vec3 velocity = local.getDeltaMovement();
    double speed = velocity.length();
    if (query.strength() <= 0.0 || speed < 1.0e-3) return;

    Vec3[] basis = perpendicular(velocity.scale(1.0 / speed));
    Vec3 centre = local.position().add(0, 0.4, 0);
    int count = (int) Math.ceil(query.strength() * MAX_SPEED_LINES);
    for (int i = 0; i < count; i++) {
      gustPast(level, centre, velocity, basis);
    }

    if (query.lateralOffset() > OFF_CENTRE_BLOCKS) {
      Vec3 at = centre.add(velocity).add(query.toCentre().scale(query.lateralOffset() * 0.5));
      speedLine(level, at, velocity.add(query.toCentre().scale(0.15)));
    }
  }

  /**
   * Wind rushing past the local player while they skim. Their wing trails are behind them, so
   * without this a first person view shows nothing of their own flight.
   *
   * @param intensity how strong the ground effect is, in [0, 1]
   */
  static void drawSkimWind(ClientLevel level, LocalPlayer local, double intensity) {
    Vec3 velocity = local.getDeltaMovement();
    double speed = velocity.length();
    if (speed < 1.0e-3 || RANDOM.nextDouble() > intensity * SKIM_WIND_PER_TICK) return;
    Vec3[] basis = perpendicular(velocity.scale(1.0 / speed));
    gustPast(level, local.position().add(0, 0.4, 0), velocity, basis);
  }

  private static void gustPast(ClientLevel level, Vec3 centre, Vec3 velocity, Vec3[] basis) {
    double radius = SPEED_LINE_INNER + RANDOM.nextDouble() * SPEED_LINE_SPREAD;
    double ahead = 2.0 + RANDOM.nextDouble() * 3.0;
    Vec3 at =
        centre
            .add(velocity.scale(ahead))
            .add(onCircle(basis, RANDOM.nextDouble() * Mth.TWO_PI, radius));
    speedLine(level, at, velocity.scale(-0.3));
  }

  private static void speedLine(ClientLevel level, Vec3 at, Vec3 motion) {
    level.addParticle(
        ModParticles.draftActive(), at.x, at.y, at.z, motion.x, motion.y, motion.z);
  }

  /** Two unit vectors square to a unit heading and to each other. */
  private static Vec3[] perpendicular(Vec3 heading) {
    Vec3 right = heading.cross(UP);
    right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
    return new Vec3[] {right, right.cross(heading)};
  }

  private static Vec3 onCircle(Vec3[] basis, double angle, double radius) {
    return basis[0]
        .scale(Math.cos(angle) * radius)
        .add(basis[1].scale(Math.sin(angle) * radius));
  }
}
