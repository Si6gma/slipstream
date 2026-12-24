package com.si6gma.slipstream.client;

import com.si6gma.slipstream.ModParticles;
import com.si6gma.slipstream.SlipstreamConfig;
import com.si6gma.slipstream.draft.DraftQuery;
import com.si6gma.slipstream.draft.WakeSample;
import com.si6gma.slipstream.draft.WakeTracker;
import com.si6gma.slipstream.draft.WakeTrail;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Draws wakes and the feedback for riding one. Purely visual; applies no force. */
final class DraftVisuals {

  private static final RandomSource RANDOM = RandomSource.create();
  private static final Vec3 UP = new Vec3(0, 1, 0);

  /** Distance of each wake strand from the centre line, roughly a wing's length. */
  private static final double HELIX_RADIUS = 0.8;

  /** Radians the pair of strands turns about the centre line per sample. */
  private static final double HELIX_TWIST = 0.45;

  /** Longest gap between samples still drawn as one strand. Beyond it the glider teleported. */
  private static final double MAX_SEGMENT_BLOCKS = 12.0;

  /** Samples between hoops on a ridden wake. */
  private static final int RING_SPACING = 8;

  /** Share of a wake's life over which hoops are drawn, so they stop before the draft does. */
  private static final double RING_MAX_AGE = 0.8;

  private static final int MAX_SPEED_LINES = 5;

  /** Speed lines stay this far from the line of sight, so they frame the view, not fill it. */
  private static final double SPEED_LINE_INNER = 0.9;

  private static final double SPEED_LINE_SPREAD = 1.3;

  /** Chance per tick of a gust line at full ground effect. */
  private static final double SKIM_WIND_PER_TICK = 0.7;

  /** Off centre distance worth pointing out. */
  private static final double OFF_CENTRE_BLOCKS = 0.4;

  private DraftVisuals() {}

  /**
   * Draws every tracked wake but our own, which would sit behind the camera and read as exhaust.
   *
   * @param draftedLeader the player whose wake the local player is riding, or null for none
   */
  static void drawWakes(
      ClientLevel level,
      SlipstreamConfig cfg,
      WakeTracker wakes,
      int now,
      UUID draftedLeader,
      UUID self) {
    if (cfg.wakeLifetimeTicks <= 0) return;
    for (UUID id : wakes.ids()) {
      if (id.equals(self)) continue;
      WakeTrail trail = wakes.trailFor(id);
      drawNewestSegment(cfg, trail, now);
      if (id.equals(draftedLeader)) drawRings(level, cfg, trail, now);
    }
  }

  /**
   * Extends a wake's two strands by the stretch just flown. Each stretch is drawn once and lives
   * exactly as long as the wake is draftable, so what you can see is what you can ride.
   */
  private static void drawNewestSegment(SlipstreamConfig cfg, WakeTrail trail, int now) {
    if (trail.size() < 2 || trail.sampleAt(0).tick() != now) return;
    Vec3 to = trail.sampleAt(0).position();
    Vec3 from = trail.sampleAt(1).position();
    Vec3 path = to.subtract(from);
    double length = path.length();
    if (length < 1.0e-3 || length > MAX_SEGMENT_BLOCKS) return;

    Vec3[] basis = perpendicular(path.scale(1.0 / length));
    int interval = Math.max(1, cfg.wakeSampleIntervalTicks);
    double angle = Math.floorDiv(now, interval) * HELIX_TWIST;
    for (int strand = 0; strand < 2; strand++) {
      double phase = angle + strand * Math.PI;
      Vec3 start = from.add(onCircle(basis, phase - HELIX_TWIST, HELIX_RADIUS));
      Vec3 end = to.add(onCircle(basis, phase, HELIX_RADIUS));
      strand(start, end, cfg.wakeLifetimeTicks);
    }
  }

  private static void strand(Vec3 start, Vec3 end, int lifetime) {
    Minecraft client = Minecraft.getInstance();
    // Going straight to the engine is what allows a lifetime per wake, but it also skips the check
    // that honours the player's particle setting.
    if (client.options.particles().get() == ParticleStatus.MINIMAL) return;
    Vec3 middle = start.add(end).scale(0.5);
    Vec3 span = end.subtract(start);
    var particle =
        client.particleEngine.createParticle(
            ModParticles.wakeTrail(), middle.x, middle.y, middle.z, span.x, span.y, span.z);
    if (particle != null) particle.setLifetime(lifetime);
  }

  /** Hoops along the ridden wake, stepping toward the leader so they lead the eye that way. */
  private static void drawRings(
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
      Vec3 at = sample.position();
      Vec3 heading = at.subtract(trail.sampleAt(i + 1).position());
      if (heading.lengthSqr() < 1.0e-6) continue;
      level.addParticle(
          ModParticles.wakeRing(), at.x, at.y, at.z, heading.x, heading.y, heading.z);
    }
  }

  /**
   * Feedback on how hard the local player is drafting. Speed lines rush past at a density set by
   * draft strength, and when off the centre line a couple more point toward it, so the correction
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
      for (int i = 1; i <= 2; i++) {
        Vec3 at = centre.add(velocity).add(query.toCentre().scale(query.lateralOffset() * i / 3.0));
        speedLine(level, at, velocity.add(query.toCentre().scale(0.15)));
      }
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
