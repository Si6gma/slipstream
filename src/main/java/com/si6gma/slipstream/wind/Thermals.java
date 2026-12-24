package com.si6gma.slipstream.wind;

/**
 * Where warm air breaks away from the ground. Real thermals form at scattered spots and leave from
 * the same ones all day, so each {@link #SPACING} block square has one fixed spot of its own.
 */
final class Thermals {

  private static final int SPACING = 130;

  /** Blocks from its square's edge that a thermal keeps, so neighbours stay apart. */
  private static final int MARGIN = 30;

  private static final double MIN_RADIUS = 26.0;
  private static final double RADIUS_SPREAD = 14.0;

  private Thermals() {}

  /** How strong the thermals are over this column, 0 to 1. */
  static double at(double x, double z) {
    int squareX = (int) Math.floor(x / SPACING);
    int squareZ = (int) Math.floor(z / SPACING);
    double strongest = 0.0;
    for (int dz = -1; dz <= 1; dz++) {
      for (int dx = -1; dx <= 1; dx++) {
        long random = scramble(squareX + dx, squareZ + dz);
        double room = SPACING - 2.0 * MARGIN;
        double centreX = (squareX + dx) * SPACING + MARGIN + room * fraction(random);
        double centreZ = (squareZ + dz) * SPACING + MARGIN + room * fraction(random >>> 16);
        double radius = MIN_RADIUS + RADIUS_SPREAD * fraction(random >>> 32);
        double distance = Math.hypot(x - centreX, z - centreZ) / radius;
        strongest = Math.max(strongest, Math.exp(-distance * distance));
      }
    }
    return strongest;
  }

  private static double fraction(long bits) {
    return (bits & 0xFFFF) / 65536.0;
  }

  /** SplitMix64's mixing step. */
  private static long scramble(int x, int z) {
    long h = x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL;
    h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
    h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
    return h ^ (h >>> 31);
  }
}
