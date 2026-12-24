package com.si6gma.slipstream.wind;

/**
 * What the wind needs to know about the ground, one value per column of a {@link WindGrid}.
 *
 * @param height world y of the surface
 * @param sunHeat how well the surface turns sunlight into rising air, 0 to 1
 * @param fireHeat how much of the surface is hot by itself, like lava, 0 to 1
 */
public record Terrain(WindGrid grid, double[] height, double[] sunHeat, double[] fireHeat) {}
