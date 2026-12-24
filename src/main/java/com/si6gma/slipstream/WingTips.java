package com.si6gma.slipstream;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Where a glider's elytra tips really are. Vanilla spreads the wings in level flight and folds them
 * back in a dive, so this follows its model and animation rather than assuming a fixed span.
 *
 * @param left left tip, relative to the glider's position
 * @param right right tip, relative to the glider's position
 */
public record WingTips(Vec3 left, Vec3 right) {

  /** Blocks per model pixel, including the slight shrink vanilla applies to players. */
  private static final double PIXEL = 0.9375 / 16.0;

  /** Pixels from the feet up to the shoulders, which is where the model's own origin is. */
  private static final double SHOULDER_HEIGHT = 24.016;

  /** Pixels from the spine out to a wing's hinge. */
  private static final double HINGE_OUT = 5.0;

  /** Pixels the elytra sits behind the body. */
  private static final double HINGE_BACK = 2.0;

  /** Pixels along and across a wing from its hinge to the tip. */
  private static final double WING_LENGTH = 20.0;

  private static final double WING_WIDTH = 5.0;

  /** Ticks vanilla takes to tip a player from upright to flat once they start gliding. */
  private static final double TIP_OVER_TICKS = 10.0;

  public static WingTips of(Player glider, float partialTick) {
    double ticks = glider.getFallFlyingTicks() + partialTick;
    return of(
        glider.elytraAnimationState.getRotX(partialTick),
        glider.elytraAnimationState.getRotZ(partialTick),
        glider.getXRot(partialTick),
        Mth.rotLerp(partialTick, glider.yBodyRotO, glider.yBodyRot),
        Math.min(1.0, ticks * ticks / (TIP_OVER_TICKS * TIP_OVER_TICKS)));
  }

  /**
   * @param wingX vanilla's elytra x rotation in radians, how far the wings lift off the back
   * @param wingZ vanilla's elytra z rotation in radians, from folded near 0 to spread at -PI / 2
   * @param pitch look pitch in degrees, positive down
   * @param bodyYaw body yaw in degrees
   * @param flat 0 upright to 1 fully in the gliding pose
   */
  static WingTips of(double wingX, double wingZ, double pitch, double bodyYaw, double flat) {
    // The tip in the model's own frame: out from the spine, down toward the feet, back.
    double down = WING_LENGTH * Math.cos(wingX);
    double out = HINGE_OUT - WING_WIDTH * Math.cos(wingZ) - down * Math.sin(wingZ);
    double below = -WING_WIDTH * Math.sin(wingZ) + down * Math.cos(wingZ);
    double behind = HINGE_BACK + WING_LENGTH * Math.sin(wingX);

    // Then the gliding pose, which swings the whole body about the feet.
    double height = SHOULDER_HEIGHT - below;
    double lean = Math.toRadians(90.0 + pitch) * flat;
    double forward = height * Math.sin(lean) - behind * Math.cos(lean);
    double up = height * Math.cos(lean) + behind * Math.sin(lean);

    double yaw = Math.toRadians(bodyYaw);
    Vec3 ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
    Vec3 middle = ahead.scale(forward * PIXEL).add(0, up * PIXEL, 0);
    Vec3 side = right.scale(out * PIXEL);
    return new WingTips(middle.subtract(side), middle.add(side));
  }
}
