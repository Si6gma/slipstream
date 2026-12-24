package com.si6gma.slipstream;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public class ModParticles {

  private static SimpleParticleType WAKE_TRAIL;
  private static SimpleParticleType DRAFT_ACTIVE;
  private static SimpleParticleType WAKE_RING;
  private static SimpleParticleType WATER_SPRAY;
  private static SimpleParticleType WATER_RIPPLE;
  private static SimpleParticleType SPRAY_MIST;
  private static SimpleParticleType SURFACE_DUST;
  private static SimpleParticleType WIND_WISP;

  /** One length of the trail off a glider's wingtip, which is also the wake others can ride. */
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

  /** A puff of dust in the colour of the ground below it. */
  public static SimpleParticleType surfaceDust() {
    return SURFACE_DUST;
  }

  /** A wisp of air riding the wind wherever that goes. */
  public static SimpleParticleType windWisp() {
    return WIND_WISP;
  }

  public static void register() {
    WAKE_TRAIL = register("wake_trail");
    DRAFT_ACTIVE = register("draft_active");
    WAKE_RING = register("wake_ring");
    WATER_SPRAY = register("water_spray");
    WATER_RIPPLE = register("water_ripple");
    SPRAY_MIST = register("spray_mist");
    SURFACE_DUST = register("surface_dust");
    WIND_WISP = register("wind_wisp");
  }

  @SuppressWarnings("null")
  private static SimpleParticleType register(String name) {
    return Registry.register(
        BuiltInRegistries.PARTICLE_TYPE,
        Identifier.fromNamespaceAndPath(Slipstream.MOD_ID, name),
        FabricParticleTypes.simple());
  }
}
