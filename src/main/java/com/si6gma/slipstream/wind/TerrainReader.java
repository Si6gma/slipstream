package com.si6gma.slipstream.wind;

import static com.si6gma.slipstream.wind.WindGrid.CELL;
import static com.si6gma.slipstream.wind.WindGrid.WIDE;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Reads the ground under a {@link WindGrid} out of the world. */
final class TerrainReader {

  /** Offsets within a cell of the columns looked at. */
  private static final int[] SAMPLES = {1, 3};

  private static final double SAND_HEAT = 1.0;
  private static final double ROCK_HEAT = 0.7;
  private static final double GRASS_HEAT = 0.6;
  private static final double WOODS_HEAT = 0.5;

  private TerrainReader() {}

  static Terrain read(Level level, WindGrid grid) {
    double[] height = new double[WIDE * WIDE];
    double[] sunHeat = new double[WIDE * WIDE];
    double[] fireHeat = new double[WIDE * WIDE];
    BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    double share = 1.0 / (SAMPLES.length * SAMPLES.length);
    for (int k = 0; k < WIDE; k++) {
      for (int i = 0; i < WIDE; i++) {
        int column = WindGrid.column(i, k);
        int cornerX = grid.minX() + i * CELL;
        int cornerZ = grid.minZ() + k * CELL;
        double warmth = 0.0;
        for (int dz : SAMPLES) {
          for (int dx : SAMPLES) {
            int x = cornerX + dx;
            int z = cornerZ + dz;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            height[column] += top * share;
            BlockState surface = level.getBlockState(pos.set(x, top - 1, z));
            if (surface.getFluidState().is(FluidTags.LAVA) || surface.is(Blocks.MAGMA_BLOCK)) {
              fireHeat[column] += share;
            } else {
              warmth += sunHeat(surface) * share;
            }
          }
        }
        double half = CELL / 2.0;
        sunHeat[column] = warmth * Thermals.at(cornerX + half, cornerZ + half);
      }
    }
    return new Terrain(grid, height, sunHeat, fireHeat);
  }

  /** Dry, dark or bare ground heats up. Water, snow and ice do not. */
  private static double sunHeat(BlockState surface) {
    if (!surface.getFluidState().isEmpty()) return 0.0;
    if (surface.is(BlockTags.SNOW) || surface.is(BlockTags.ICE) || surface.isAir()) return 0.0;
    if (surface.is(BlockTags.SAND) || surface.is(BlockTags.TERRACOTTA)) return SAND_HEAT;
    if (surface.is(BlockTags.LEAVES)) return WOODS_HEAT;
    if (surface.is(BlockTags.DIRT) || surface.is(Blocks.GRASS_BLOCK)) return GRASS_HEAT;
    return ROCK_HEAT;
  }
}
