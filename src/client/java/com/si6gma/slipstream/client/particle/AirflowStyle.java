package com.si6gma.slipstream.client.particle;

/**
 * How one Slipstream particle looks and moves.
 *
 * @param facing which way the quad points
 * @param sprites whether the sprites are frames to play through or variants to pick from
 * @param rgb tint, 0xRRGGBB
 * @param alpha peak opacity. The particle shader discards anything under 0.1, so keep well above it
 * @param startSize half width in blocks at birth, or per block of spawn velocity for ribbons
 * @param endSize the same at death
 * @param life shortest lifetime in ticks
 * @param lifeSpread extra lifetime added at random, at least 1
 * @param motion share of the spawn velocity that becomes real movement
 * @param gravity vanilla gravity units, 0.04 blocks per tick squared each
 * @param friction share of velocity kept each tick
 * @param spin radians of roll per tick
 * @param glows drawn at full brightness, so it still reads as a cue at night
 */
public record AirflowStyle(
    Facing facing,
    Sprites sprites,
    int rgb,
    float alpha,
    float startSize,
    float endSize,
    int life,
    int lifeSpread,
    float motion,
    float gravity,
    float friction,
    float spin,
    boolean glows) {

  /** Which way the quad points. */
  public enum Facing {
    /** At the camera, like a vanilla particle. */
    CAMERA,
    /** Stretched along the velocity. */
    ALONG,
    /** Stretched along the spawn velocity, and sized by how long that velocity is. */
    RIBBON,
    /** Square on to the spawn velocity, like a hoop you fly through. */
    ACROSS,
    /** Lying on the surface. */
    FLAT
  }

  /** What the sprite list means. */
  public enum Sprites {
    FRAMES,
    VARIANTS
  }

  /** Vapour off your wingtips. One is emitted every two ticks, so 2.0 makes neighbours overlap. */
  public static final AirflowStyle WING_RIBBON =
      new AirflowStyle(
          Facing.RIBBON, Sprites.FRAMES, 0xFFFFFF, 0.65f, 2.0f, 2.0f, 16, 6, 0.02f, 0.0f, 0.95f,
          0.0f, false);

  /** Someone else's wake. Tint and lifetime are set per wake by DraftVisuals. */
  public static final AirflowStyle WAKE_RIBBON =
      new AirflowStyle(
          Facing.RIBBON, Sprites.FRAMES, 0x9EC7FF, 0.80f, 1.2f, 1.2f, 60, 1, 0.0f, 0.0f, 1.0f,
          0.0f, false);

  /** Air rushing past while you draft. */
  public static final AirflowStyle SPEED_LINE =
      new AirflowStyle(
          Facing.ALONG, Sprites.FRAMES, 0xBFF6FF, 0.75f, 0.55f, 0.95f, 7, 4, 1.0f, 0.0f, 0.98f,
          0.0f, true);

  /** Hoops around the wake you are riding. */
  public static final AirflowStyle WAKE_RING =
      new AirflowStyle(
          Facing.ACROSS, Sprites.FRAMES, 0x7FEBFF, 0.55f, 0.7f, 1.9f, 12, 3, 0.0f, 0.0f, 1.0f,
          0.07f, true);

  /** Droplets off the water. */
  public static final AirflowStyle WATER_SPRAY =
      new AirflowStyle(
          Facing.ALONG, Sprites.VARIANTS, 0xDDF1FF, 0.90f, 0.19f, 0.10f, 16, 10, 1.0f, 1.0f,
          0.98f, 0.0f, false);

  /** Foam spreading on the water. */
  public static final AirflowStyle WATER_RIPPLE =
      new AirflowStyle(
          Facing.FLAT, Sprites.FRAMES, 0xEAF7FF, 0.70f, 0.35f, 1.60f, 20, 8, 0.0f, 0.0f, 1.0f,
          0.0f, false);

  /** Mist over the water. */
  public static final AirflowStyle SPRAY_MIST =
      new AirflowStyle(
          Facing.CAMERA, Sprites.VARIANTS, 0xEEF8FF, 0.50f, 0.35f, 1.20f, 16, 10, 1.0f, -0.02f,
          0.92f, 0.02f, false);

  /** Dust off the ground. Tinted by the block below at spawn. */
  public static final AirflowStyle SURFACE_DUST =
      new AirflowStyle(
          Facing.CAMERA, Sprites.VARIANTS, 0xFFFFFF, 0.65f, 0.30f, 1.10f, 14, 10, 1.0f, -0.02f,
          0.90f, 0.03f, false);
}
