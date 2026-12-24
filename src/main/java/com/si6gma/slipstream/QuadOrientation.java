package com.si6gma.slipstream;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Rotations for particle quads that should not simply face the camera.
 *
 * <p>A quad is drawn in its local xy plane and is only visible from its local +z side, so every
 * rotation here keeps +z on the viewer's side.
 */
public final class QuadOrientation {

  private static final float EPSILON = 1.0e-4f;

  private QuadOrientation() {}

  /**
   * Local x along the axis, turned about it to face the viewer. For ribbons and streaks.
   *
   * @param axis direction to stretch along, any length
   * @param toCamera from the quad to the camera, any length
   */
  public static Quaternionf along(Vector3fc axis, Vector3fc toCamera) {
    if (axis.lengthSquared() < EPSILON * EPSILON) return new Quaternionf();
    Vector3f x = new Vector3f(axis).normalize();
    Vector3f y = new Vector3f(toCamera).cross(x);
    // Looking straight down the axis leaves no preferred side, so any perpendicular will do.
    if (y.lengthSquared() < EPSILON * EPSILON) y = anyPerpendicular(x);
    y.normalize();
    return fromAxes(x, y);
  }

  /** Local z along the axis, flipped to whichever end the viewer is at. For hoops. */
  public static Quaternionf across(Vector3fc axis, Vector3fc toCamera) {
    if (axis.lengthSquared() < EPSILON * EPSILON) return new Quaternionf();
    Vector3f z = new Vector3f(axis).normalize();
    if (z.dot(toCamera) < 0.0f) z.negate();
    Vector3f x = anyPerpendicular(z).normalize();
    return fromAxes(x, new Vector3f(z).cross(x));
  }

  /** Lying flat, face up. */
  public static Quaternionf flat() {
    return new Quaternionf().rotationX((float) (-Math.PI / 2.0));
  }

  private static Vector3f anyPerpendicular(Vector3f v) {
    Vector3f reference =
        Math.abs(v.y) < 0.9f ? new Vector3f(0.0f, 1.0f, 0.0f) : new Vector3f(1.0f, 0.0f, 0.0f);
    return reference.cross(v);
  }

  private static Quaternionf fromAxes(Vector3f x, Vector3f y) {
    Vector3f z = new Vector3f(x).cross(y);
    return new Quaternionf().setFromNormalized(new Matrix3f(x, y, z));
  }
}
