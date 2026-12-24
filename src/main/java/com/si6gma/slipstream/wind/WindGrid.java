package com.si6gma.slipstream.wind;

/**
 * The box of air the wind is worked out in: {@link #WIDE} by {@link #TALL} by {@link #WIDE} cells of
 * {@link #CELL} blocks, aligned to the world so that neighbouring boxes agree.
 *
 * @param minX world block coordinates of the lowest corner, multiples of the cell size
 */
public record WindGrid(int minX, int minY, int minZ) {

  public static final int CELL = 4;
  public static final int WIDE = 48;
  public static final int TALL = 32;

  /** The box centred on this position. */
  public static WindGrid around(double x, double y, double z) {
    return new WindGrid(
        corner(x, WIDE), corner(y, TALL), corner(z, WIDE));
  }

  private static int corner(double centre, int cells) {
    return ((int) Math.floor(centre / CELL) - cells / 2) * CELL;
  }

  /** The largest of the distances from the middle, as a share of the way to the edge. */
  public double eccentricity(double x, double y, double z) {
    double halfWide = WIDE * CELL / 2.0;
    double halfTall = TALL * CELL / 2.0;
    return Math.max(
        Math.abs(y - minY - halfTall) / halfTall,
        Math.max(Math.abs(x - minX - halfWide), Math.abs(z - minZ - halfWide)) / halfWide);
  }

  static int column(int i, int k) {
    return k * WIDE + i;
  }
}
