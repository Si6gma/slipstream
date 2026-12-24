package com.si6gma.slipstream.wind;

import static com.si6gma.slipstream.wind.WindGrid.CELL;
import static com.si6gma.slipstream.wind.WindGrid.TALL;
import static com.si6gma.slipstream.wind.WindGrid.WIDE;

/**
 * Works out how air flows over real terrain.
 *
 * <p>It starts from a guess, such as a steady breeze that ignores the hills, then finds the smallest
 * change that makes air neither pile up nor vanish anywhere and never pass through the ground. That
 * alone sends it up windward slopes, down the far side, faster over ridges and through gaps. It is
 * the approach used to forecast wind over mountains for wildfires.
 *
 * <p>Velocities live on the faces between cells. A face half buried in a hillside lets half as much
 * air through, which is what lets slopes behave as slopes and not as staircases.
 */
public final class WindSolver {

  /** Blocks above the ground at which friction with it stops mattering. */
  private static final double FRICTION_DEPTH = 30.0;

  /** Share of the free wind left right at the ground. */
  private static final double GROUND_WIND = 0.6;

  /** Wind picks up with altitude, reaching {@link #ALTITUDE_GAIN} more this far above the sea. */
  private static final double ALTITUDE_RANGE = 160.0;

  private static final double ALTITUDE_GAIN = 0.4;
  private static final double SEA_LEVEL = 63.0;

  /** Hot air needs this many blocks to get going, and has cooled off by this height. */
  private static final double HEAT_START = 8.0;

  private static final double HEAT_TOP = 110.0;

  /**
   * How much more readily a breeze is turned up or down than sideways. Forecasters raise this on
   * unstable days, when air goes over hills instead of around them. Minecraft's hills are small, so
   * without it their lift would be gone a few blocks above the grass.
   */
  private static final float UNSTABLE = 4.0f;

  /** Thermals make their own way up and need no help. */
  private static final float NEUTRAL = 1.0f;

  /** Over-relaxation close to the best value for a grid this size. */
  private static final float RELAXATION = 1.85f;

  private static final int MAX_SWEEPS = 160;

  /** Largest leftover imbalance to accept, as a share of a unit wind. */
  private static final float TOLERANCE = 0.002f;

  private static final int SX = WIDE + 1;
  private static final int SY = TALL + 1;

  private final Terrain terrain;

  /** Open share of each face, from 0 for rock to 1 for air. */
  private final float[] openX = new float[SX * TALL * WIDE];

  private final float[] openY = new float[WIDE * SY * WIDE];
  private final float[] openZ = new float[WIDE * TALL * SX];

  private WindSolver(Terrain terrain) {
    this.terrain = terrain;
    openFaces();
  }

  /** Takes tens of milliseconds, so not for the game's own threads. */
  public static WindField solve(Terrain terrain) {
    WindSolver solver = new WindSolver(terrain);
    return new WindField(
        terrain,
        solver.balance(solver.breeze(true), UNSTABLE),
        solver.balance(solver.breeze(false), UNSTABLE),
        solver.balance(solver.heat(terrain.sunHeat()), NEUTRAL),
        solver.balance(solver.heat(terrain.fireHeat()), NEUTRAL));
  }

  /** Air velocity on every face, along that face's axis. */
  record Flow(float[] x, float[] y, float[] z) {
    static Flow still() {
      return new Flow(
          new float[SX * TALL * WIDE], new float[WIDE * SY * WIDE], new float[WIDE * TALL * SX]);
    }
  }

  static int faceX(int i, int j, int k) {
    return (k * TALL + j) * SX + i;
  }

  static int faceY(int i, int j, int k) {
    return (k * SY + j) * WIDE + i;
  }

  static int faceZ(int i, int j, int k) {
    return (k * TALL + j) * WIDE + i;
  }

  /** Cells carry a border one deep, always at zero pressure, which is the open sky around the box. */
  private static int cell(int i, int j, int k) {
    return ((k + 1) * (TALL + 2) + j + 1) * (WIDE + 2) + i + 1;
  }

  /** Surface height of a column in cells above the bottom of the grid. Off the edge, the nearest. */
  private double groundAt(int i, int k) {
    int column = WindGrid.column(Math.clamp(i, 0, WIDE - 1), Math.clamp(k, 0, WIDE - 1));
    return (terrain.height()[column] - terrain.grid().minY()) / CELL;
  }

  private double groundAtFaceX(int i, int k) {
    return Math.max(groundAt(i - 1, k), groundAt(i, k));
  }

  private double groundAtFaceZ(int i, int k) {
    return Math.max(groundAt(i, k - 1), groundAt(i, k));
  }

  private void openFaces() {
    for (int k = 0; k <= WIDE; k++) {
      for (int j = 0; j <= TALL; j++) {
        for (int i = 0; i <= WIDE; i++) {
          if (j < TALL && k < WIDE) openX[faceX(i, j, k)] = above(j, groundAtFaceX(i, k));
          if (j < TALL && i < WIDE) openZ[faceZ(i, j, k)] = above(j, groundAtFaceZ(i, k));
          if (i < WIDE && k < WIDE) openY[faceY(i, j, k)] = j >= groundAt(i, k) ? 1.0f : 0.0f;
        }
      }
    }
  }

  /** For each cell, 1 / how easily pressure escapes it, or 0 for cells inside the ground. */
  private float[] weights(float upward) {
    float[] weight = new float[(WIDE + 2) * (TALL + 2) * (WIDE + 2)];
    for (int k = 0; k < WIDE; k++) {
      for (int j = 0; j < TALL; j++) {
        for (int i = 0; i < WIDE; i++) {
          float open =
              openX[faceX(i, j, k)]
                  + openX[faceX(i + 1, j, k)]
                  + upward * (openY[faceY(i, j, k)] + openY[faceY(i, j + 1, k)])
                  + openZ[faceZ(i, j, k)]
                  + openZ[faceZ(i, j, k + 1)];
          weight[cell(i, j, k)] = open > 0.0f ? 1.0f / open : 0.0f;
        }
      }
    }
    return weight;
  }

  /** How much of the cell-high stretch starting at j is above the ground. */
  private static float above(int j, double ground) {
    return (float) Math.clamp(j + 1 - ground, 0.0, 1.0);
  }

  /** A unit wind along x or z that has not noticed the terrain yet. */
  private Flow breeze(boolean alongX) {
    Flow flow = Flow.still();
    for (int k = 0; k <= WIDE; k++) {
      for (int j = 0; j < TALL; j++) {
        for (int i = 0; i <= WIDE; i++) {
          if (alongX && k < WIDE) flow.x[faceX(i, j, k)] = freeWind(j, groundAtFaceX(i, k));
          if (!alongX && i < WIDE) flow.z[faceZ(i, j, k)] = freeWind(j, groundAtFaceZ(i, k));
        }
      }
    }
    return flow;
  }

  private float freeWind(int j, double ground) {
    double clearance = (j + 0.5 - ground) * CELL;
    double friction =
        GROUND_WIND + (1.0 - GROUND_WIND) * Math.clamp(clearance / FRICTION_DEPTH, 0.0, 1.0);
    double altitude = terrain.grid().minY() + (j + 0.5) * CELL - SEA_LEVEL;
    double gain = 1.0 + ALTITUDE_GAIN * Math.clamp(altitude / ALTITUDE_RANGE, 0.0, 1.0);
    return (float) (friction * gain);
  }

  /** Air rising off the hot parts of the ground at up to about one block per tick. */
  private Flow heat(double[] heat) {
    Flow flow = Flow.still();
    for (int k = 0; k < WIDE; k++) {
      for (int i = 0; i < WIDE; i++) {
        double strength = heat[WindGrid.column(i, k)];
        if (strength <= 0.0) continue;
        double ground = groundAt(i, k);
        for (int j = 0; j <= TALL; j++) {
          double clearance = (j - ground) * CELL;
          if (clearance <= 0.0 || clearance >= HEAT_TOP) continue;
          double rise = clearance / (clearance + HEAT_START) * (1.0 - clearance / HEAT_TOP);
          flow.y[faceY(i, j, k)] = (float) (strength * rise);
        }
      }
    }
    return flow;
  }

  /**
   * Finds the pressure that cancels every imbalance, then lets it push the air.
   *
   * @param upward how much harder pressure pushes vertically than sideways
   */
  private Flow balance(Flow flow, float upward) {
    float[] weight = weights(upward);
    float[] excess = new float[weight.length];
    float worst = 0.0f;
    for (int k = 0; k < WIDE; k++) {
      for (int j = 0; j < TALL; j++) {
        for (int i = 0; i < WIDE; i++) {
          float out = outflow(flow, i, j, k);
          excess[cell(i, j, k)] = out;
          worst = Math.max(worst, Math.abs(out));
        }
      }
    }
    if (worst <= TOLERANCE) return flow;

    float[] pressure = new float[weight.length];
    for (int sweep = 0; sweep < MAX_SWEEPS; sweep++) {
      float change = 
          Math.max(
              relax(pressure, excess, weight, upward, 0),
              relax(pressure, excess, weight, upward, 1));
      if (change < TOLERANCE * 0.1f) break;
    }
    push(flow, pressure, upward);
    return flow;
  }

  /** Net air leaving a cell through its open faces. */
  float outflow(Flow flow, int i, int j, int k) {
    int x = faceX(i, j, k);
    int y = faceY(i, j, k);
    int z = faceZ(i, j, k);
    int zNext = faceZ(i, j, k + 1);
    return openX[x + 1] * flow.x[x + 1]
        - openX[x] * flow.x[x]
        + openY[y + WIDE] * flow.y[y + WIDE]
        - openY[y] * flow.y[y]
        + openZ[zNext] * flow.z[zNext]
        - openZ[z] * flow.z[z];
  }

  /** One pass over every other cell, chessboard fashion. Returns the largest change made. */
  private float relax(
      float[] pressure, float[] excess, float[] weight, float upward, int colour) {
    final int up = WIDE + 2;
    final int south = (WIDE + 2) * (TALL + 2);
    float largest = 0.0f;
    for (int k = 0; k < WIDE; k++) {
      for (int j = 0; j < TALL; j++) {
        for (int i = (j + k + colour) & 1; i < WIDE; i += 2) {
          int c = cell(i, j, k);
          if (weight[c] == 0.0f) continue;
          int x = faceX(i, j, k);
          int y = faceY(i, j, k);
          float around =
              openX[x] * pressure[c - 1]
                  + openX[x + 1] * pressure[c + 1]
                  + upward * (openY[y] * pressure[c - up] + openY[y + WIDE] * pressure[c + up])
                  + openZ[faceZ(i, j, k)] * pressure[c - south]
                  + openZ[faceZ(i, j, k + 1)] * pressure[c + south];
          float change = RELAXATION * ((around - excess[c]) * weight[c] - pressure[c]);
          pressure[c] += change;
          largest = Math.max(largest, Math.abs(change));
        }
      }
    }
    return largest;
  }

  private void push(Flow flow, float[] pressure, float upward) {
    for (int k = 0; k <= WIDE; k++) {
      for (int j = 0; j <= TALL; j++) {
        for (int i = 0; i <= WIDE; i++) {
          float here = pressure[cell(i, j, k)];
          if (j < TALL && k < WIDE) {
            int x = faceX(i, j, k);
            flow.x[x] = openX[x] > 0.0f ? flow.x[x] - here + pressure[cell(i - 1, j, k)] : 0.0f;
          }
          if (i < WIDE && k < WIDE) {
            int y = faceY(i, j, k);
            float pushed = flow.y[y] - upward * (here - pressure[cell(i, j - 1, k)]);
            flow.y[y] = openY[y] > 0.0f ? pushed : 0.0f;
          }
          if (i < WIDE && j < TALL) {
            int z = faceZ(i, j, k);
            flow.z[z] = openZ[z] > 0.0f ? flow.z[z] - here + pressure[cell(i, j, k - 1)] : 0.0f;
          }
        }
      }
    }
  }

  /** Test hook: the largest imbalance left anywhere in a solved flow. */
  static float worstImbalance(Terrain terrain, Flow flow) {
    WindSolver solver = new WindSolver(terrain);
    float worst = 0.0f;
    for (int k = 0; k < WIDE; k++) {
      for (int j = 0; j < TALL; j++) {
        for (int i = 0; i < WIDE; i++) {
          worst = Math.max(worst, Math.abs(solver.outflow(flow, i, j, k)));
        }
      }
    }
    return worst;
  }
}
