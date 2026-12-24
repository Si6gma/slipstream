package com.si6gma.slipstream;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Ground effect particle geometry. Side agnostic; the sink decides where particles go. */
public final class GroundEffectParticles {

  /** Blocks from the player's centre to each wingtip. */
  private static final double WING_OFFSET = 1.2;

  /** Ticks of flight each ribbon trails behind the wingtip, matching how often one is emitted. */
  private static final double RIBBON_TRAIL_TICKS = 2.0;

  /** Just clear of the surface, so foam does not flicker against the water. */
  private static final double RIPPLE_LIFT = 0.03;

  private GroundEffectParticles() {}

  public static void emit(
      GroundEffectSample s,
      SlipstreamConfig cfg,
      int tick,
      RandomSource random,
      Vec3 pos,
      ParticleSink sink) {
    if (!cfg.particlesEnabled) return;

    double hSpeed = s.hSpeed();
    double proximity = s.proximity();
    double distToSurface = s.distToSurface();
    double surfaceY = s.surfaceY();
    boolean isWater = s.isWater();
    Vec3 travelDir = s.travelDir();
    Vec3 right = s.right();
    double speedGate = cfg.effectSpeedThreshold * cfg.maxSpeedBlocksPerTick;

    // Vapour ribbons + water contact: every 2 ticks (lightweight, keep dense trail)
    if (tick % 2 == 0) {
      if (hSpeed >= speedGate) {
        emitWingRibbon(sink, pos, travelDir, right.scale(WING_OFFSET), hSpeed);
        emitWingRibbon(sink, pos, travelDir, right.scale(-WING_OFFSET), hSpeed);
      }

      if (isWater && distToSurface <= cfg.waterSprayHeightBlocks) {
        double waterProximity = 1.0 - (distToSurface / cfg.waterSprayHeightBlocks);
        int contactCount = 2 + (int) (waterProximity * 3);
        sink.burst(
            ParticleTypes.SPLASH,
            pos.x + right.x,
            surfaceY + 0.05,
            pos.z + right.z,
            contactCount,
            0.2,
            0.05,
            0.2,
            1.0);
        sink.burst(
            ParticleTypes.SPLASH,
            pos.x - right.x,
            surfaceY + 0.05,
            pos.z - right.z,
            contactCount,
            0.2,
            0.05,
            0.2,
            1.0);
        emitRipple(sink, pos.add(right), surfaceY);
        emitRipple(sink, pos.subtract(right), surfaceY);
      }
    }

    // Heavier spray/dust loops: every 3 ticks
    if (tick % 3 == 0) {
      if (isWater && distToSurface <= cfg.waterSprayHeightBlocks) {
        double waterProximity = 1.0 - (distToSurface / cfg.waterSprayHeightBlocks);

        // Wingtip spray arcs (capped at 8/side)
        int sprayCount = 2 + (int) (waterProximity * hSpeed * 6);
        for (int i = 0; i < Math.min(sprayCount, 8); i++) {
          double wingPos = 0.8 + random.nextDouble() * 0.7;
          double spawnJitter = (random.nextDouble() - 0.5) * 0.3;
          double outward = (0.10 + random.nextDouble() * 0.15) * waterProximity;
          double forward = hSpeed * (0.25 + random.nextDouble() * 0.25);
          double up = (0.18 + random.nextDouble() * 0.22) * (0.4 + 0.6 * waterProximity);
          sink.single(
              ModParticles.waterSpray(),
              pos.x + right.x * wingPos + travelDir.x * spawnJitter,
              surfaceY + 0.05,
              pos.z + right.z * wingPos + travelDir.z * spawnJitter,
              right.x * outward + travelDir.x * forward,
              up,
              right.z * outward + travelDir.z * forward,
              1.0);
          sink.single(
              ModParticles.waterSpray(),
              pos.x - right.x * wingPos + travelDir.x * spawnJitter,
              surfaceY + 0.05,
              pos.z - right.z * wingPos + travelDir.z * spawnJitter,
              -right.x * outward + travelDir.x * forward,
              up,
              -right.z * outward + travelDir.z * forward,
              1.0);
        }

        // Wake trail (capped at 5)
        int wakeCount = 1 + (int) (waterProximity * hSpeed * 3);
        for (int i = 0; i < Math.min(wakeCount, 5); i++) {
          double trailBack = 0.3 + random.nextDouble() * 2.0;
          double trailSide = (random.nextDouble() - 0.5) * 0.8;
          sink.single(
              ModParticles.waterSpray(),
              pos.x - travelDir.x * trailBack + right.x * trailSide,
              surfaceY + 0.05,
              pos.z - travelDir.z * trailBack + right.z * trailSide,
              (random.nextDouble() - 0.5) * 0.04,
              0.10 + random.nextDouble() * 0.10,
              (random.nextDouble() - 0.5) * 0.04,
              1.0);
        }

        // Mist peeling off each wingtip, only when properly low
        if (waterProximity > 0.5) {
          emitMist(sink, random, pos, travelDir, right, surfaceY);
          emitMist(sink, random, pos, travelDir, right.scale(-1.0), surfaceY);
        }

      } else if (!isWater && !s.surfaceBlock().isAir()) {
        // Ground dust (capped at 4)
        int dustCount = 1 + (int) (proximity * hSpeed * 1.5);
        var dustParticle = new BlockParticleOption(ParticleTypes.BLOCK, s.surfaceBlock());
        for (int i = 0; i < Math.min(dustCount, 4); i++) {
          double scatterX = (random.nextDouble() - 0.5) * 2.5;
          double scatterZ = (random.nextDouble() - 0.5) * 2.5;
          sink.single(
              dustParticle,
              pos.x + scatterX,
              surfaceY + 0.1,
              pos.z + scatterZ,
              scatterX * 0.04,
              0.05 + random.nextDouble() * 0.08,
              scatterZ * 0.04,
              0.0);
        }

        // Tinted dust puffs (capped at 3, only when close)
        if (proximity > 0.3) {
          int puffCount = 1 + (int) (proximity * hSpeed * 1.5);
          for (int i = 0; i < Math.min(puffCount, 3); i++) {
            sink.single(
                ModParticles.surfaceDust(),
                pos.x
                    - travelDir.x * (0.5 + random.nextDouble() * 1.5)
                    + right.x * (random.nextDouble() - 0.5),
                surfaceY + 0.2 + random.nextDouble() * 0.3,
                pos.z
                    - travelDir.z * (0.5 + random.nextDouble() * 1.5)
                    + right.z * (random.nextDouble() - 0.5),
                (random.nextDouble() - 0.5) * 0.02,
                0.03 + random.nextDouble() * 0.03,
                (random.nextDouble() - 0.5) * 0.02,
                1.0);
          }
        }
      }
    }
  }

  /** The velocity arguments give the ribbon its heading and length: see ModParticles.wingVortex. */
  private static void emitWingRibbon(
      ParticleSink sink, Vec3 pos, Vec3 travelDir, Vec3 wing, double hSpeed) {
    // Centred behind the wingtip, or half of it would poke out in front of the glider.
    double back = hSpeed * RIBBON_TRAIL_TICKS;
    sink.single(
        ModParticles.wingVortex(),
        pos.x + wing.x - travelDir.x * back,
        pos.y + 0.3,
        pos.z + wing.z - travelDir.z * back,
        travelDir.x * hSpeed,
        0.0,
        travelDir.z * hSpeed,
        1.0);
  }

  private static void emitMist(
      ParticleSink sink, RandomSource random, Vec3 pos, Vec3 travelDir, Vec3 out, double surfaceY) {
    double side = 0.8 + random.nextDouble() * 0.6;
    double back = random.nextDouble() * 1.5;
    sink.single(
        ModParticles.sprayMist(),
        pos.x + out.x * side - travelDir.x * back,
        surfaceY + 0.2 + random.nextDouble() * 0.3,
        pos.z + out.z * side - travelDir.z * back,
        out.x * 0.06 + travelDir.x * 0.10,
        0.04 + random.nextDouble() * 0.04,
        out.z * 0.06 + travelDir.z * 0.10,
        1.0);
  }

  private static void emitRipple(ParticleSink sink, Vec3 at, double surfaceY) {
    sink.single(
        ModParticles.waterRipple(), at.x, surfaceY + RIPPLE_LIFT, at.z, 0.0, 0.0, 0.0, 0.0);
  }
}
