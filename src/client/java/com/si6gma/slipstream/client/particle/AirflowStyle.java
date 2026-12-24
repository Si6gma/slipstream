package com.si6gma.slipstream.client.particle;

/**
 * How one Slipstream particle looks and moves.
 *
 * @param facing which way the quad points
 * @param sprites whether the sprites are frames to play through or variants to pick from
 * @param tint where its colour comes from
 * @param startSize half width in blocks at birth, or per block of spawn velocity for trails
 * @param endSize the same at death
 * @param life shortest lifetime in ticks
 * @param lifeSpread extra lifetime added at random, at least 1
 * @param motion share of the spawn velocity that becomes real movement
 * @param gravity vanilla gravity units, 0.04 blocks per tick squared each
 * @param friction share of velocity kept each tick
 * @param glows drawn at full brightness like vanilla's gusts, so it still reads at night
 */
public record AirflowStyle(
    Facing facing,
    Sprites sprites,
    Tint tint,
    float startSize,
    float endSize,
    int life,
    int lifeSpread,
    float motion,
    float gravity,
    float friction,
    boolean glows) {

  /** Which way the quad points. */
  public enum Facing {
    /** At the camera, like a vanilla particle. */
    CAMERA,
    /** Stretched along the velocity. */
    ALONG,
    /** Stretched along the spawn velocity, and sized by how long that velocity is. */
    TRAIL,
    /** Square on to the spawn velocity, like a hoop you fly through. */
    ACROSS,
    /** Lying on the surface, square to the block grid. */
    FLAT
  }

  /** What the sprite list means. */
  public enum Sprites {
    FRAMES,
    VARIANTS
  }

  /** Air is left the colour it is drawn. Only things made of the world take the world's colour. */
  public enum Tint {
    NONE,
    /** The biome's water. */
    WATER,
    /** The block underneath. */
    GROUND
  }

  /** Off your wingtips. One is emitted every tick, so half a tick each way lays them end to end. */
  public static final AirflowStyle WING_TRAIL =
      new AirflowStyle(
          Facing.TRAIL, Sprites.FRAMES, Tint.NONE, 0.5f, 0.5f, 14, 5, 0.0f, 0.0f, 1.0f, false);

  /** Someone else's wake. The lifetime is set per wake by DraftVisuals. */
  public static final AirflowStyle WAKE_TRAIL =
      new AirflowStyle(
          Facing.TRAIL, Sprites.FRAMES, Tint.NONE, 0.5f, 0.5f, 60, 1, 0.0f, 0.0f, 1.0f, false);

  /** Air rushing past. */
  public static final AirflowStyle GUST_LINE =
      new AirflowStyle(
          Facing.ALONG, Sprites.FRAMES, Tint.NONE, 0.7f, 0.7f, 6, 4, 1.0f, 0.0f, 0.98f, true);

  /** Hoops around the wake you are riding. */
  public static final AirflowStyle WAKE_RING =
      new AirflowStyle(
          Facing.ACROSS, Sprites.FRAMES, Tint.NONE, 1.2f, 1.6f, 11, 3, 0.0f, 0.0f, 1.0f, true);

  /** Droplets off the water. */
  public static final AirflowStyle WATER_SPRAY =
      new AirflowStyle(
          Facing.CAMERA, Sprites.VARIANTS, Tint.WATER, 0.20f, 0.20f, 16, 10, 1.0f, 1.0f, 0.98f,
          false);

  /** Foam spreading on the water. */
  public static final AirflowStyle WATER_RIPPLE =
      new AirflowStyle(
          Facing.FLAT, Sprites.FRAMES, Tint.NONE, 1.0f, 1.0f, 18, 6, 0.0f, 0.0f, 1.0f, false);

  /** Spray mist over the water. */
  public static final AirflowStyle SPRAY_MIST =
      new AirflowStyle(
          Facing.CAMERA, Sprites.FRAMES, Tint.NONE, 0.32f, 0.42f, 12, 8, 1.0f, -0.02f, 0.92f,
          false);

  /** Dust off the ground. */
  public static final AirflowStyle SURFACE_DUST =
      new AirflowStyle(
          Facing.CAMERA, Sprites.FRAMES, Tint.GROUND, 0.30f, 0.42f, 12, 8, 1.0f, -0.02f, 0.90f,
          false);
}
