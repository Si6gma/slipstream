package com.si6gma.slipstream;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public class ModParticles {

  private static SimpleParticleType WING_VORTEX;
  private static SimpleParticleType WAKE_TRAIL;
  private static SimpleParticleType DRAFT_ACTIVE;
  private static SimpleParticleType WAKE_RING;
  private static SimpleParticleType WATER_SPRAY;
  private static SimpleParticleType WATER_RIPPLE;
  private static SimpleParticleType SPRAY_MIST;
  private static SimpleParticleType SURFACE_DUST;

  /**
   * One length of wingtip vapour trail during ground effect. The velocity arguments are the
   * glider's own velocity: they set the ribbon's direction and length rather than moving it.
   */
  public static SimpleParticleType wingVortex() {
    return WING_VORTEX;
  }

  /** One length of another glider's wake. The velocity arguments are the segment it covers. */
  public static SimpleParticleType wakeTrail() {
    return WAKE_TRAIL;
  }

  /** A speed line streaming past while you draft. */
  public static SimpleParticleType draftActive() {
    return DRAFT_ACTIVE;
  }

  /** A hoop around the wake you are riding. The velocity arguments are the axis it faces along. */
  public static SimpleParticleType wakeRing() {
    return WAKE_RING;
  }

  /** A droplet thrown up from the water, which arcs and falls back. */
  public static SimpleParticleType waterSpray() {
    return WATER_SPRAY;
  }

  /** Foam spreading flat on the water. */
  public static SimpleParticleType waterRipple() {
    return WATER_RIPPLE;
  }

  /** Fine mist hanging over the water. */
  public static SimpleParticleType sprayMist() {
    return SPRAY_MIST;
  }

  /** A puff of dust in the colour of the block below it. */
  public static SimpleParticleType surfaceDust() {
    return SURFACE_DUST;
  }

  public static void register() {
    WING_VORTEX = register("wing_vortex");
    WAKE_TRAIL = register("wake_trail");
    DRAFT_ACTIVE = register("draft_active");
    WAKE_RING = register("wake_ring");
    WATER_SPRAY = register("water_spray");
    WATER_RIPPLE = register("water_ripple");
    SPRAY_MIST = register("spray_mist");
    SURFACE_DUST = register("surface_dust");
  }

  @SuppressWarnings("null")
  private static SimpleParticleType register(String name) {
    return Registry.register(
        BuiltInRegistries.PARTICLE_TYPE,
        Identifier.fromNamespaceAndPath(Slipstream.MOD_ID, name),
        FabricParticleTypes.simple());
  }
}
