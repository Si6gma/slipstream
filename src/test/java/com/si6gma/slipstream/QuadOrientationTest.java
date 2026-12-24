package com.si6gma.slipstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class QuadOrientationTest {

  private static final float TOLERANCE = 1.0e-5f;

  private static Vector3f localX(Quaternionf q) {
    return q.transform(new Vector3f(1, 0, 0));
  }

  private static Vector3f localZ(Quaternionf q) {
    return q.transform(new Vector3f(0, 0, 1));
  }

  private static void assertClose(Vector3f expected, Vector3f actual) {
    assertTrue(expected.distance(actual) < TOLERANCE, "expected " + expected + " got " + actual);
  }

  @Test
  void along_pointsLocalXDownTheAxisAndFacesTheViewer() {
    Vector3f axis = new Vector3f(2, 1, -3);
    for (Vector3f eye :
        new Vector3f[] {new Vector3f(5, 2, 1), new Vector3f(-4, -6, 2), new Vector3f(0, 9, 0)}) {
      Quaternionf q = QuadOrientation.along(axis, eye);
      assertClose(new Vector3f(axis).normalize(), localX(q));
      assertTrue(localZ(q).dot(eye) > 0, "visible side must face the viewer at " + eye);
    }
  }

  @Test
  void along_lookingStraightDownTheAxis_isStillAValidRotation() {
    Quaternionf q = QuadOrientation.along(new Vector3f(0, 0, 1), new Vector3f(0, 0, 5));
    assertTrue(q.isFinite());
    assertEquals(1.0f, q.lengthSquared(), TOLERANCE);
  }

  @Test
  void along_zeroAxis_isStillAValidRotation() {
    Quaternionf q = QuadOrientation.along(new Vector3f(), new Vector3f(1, 0, 0));
    assertTrue(q.isFinite());
    assertEquals(1.0f, q.lengthSquared(), TOLERANCE);
  }

  @Test
  void across_facesTheViewerFromEitherEnd() {
    Vector3f axis = new Vector3f(0, 0, 4);
    assertClose(
        new Vector3f(0, 0, 1), localZ(QuadOrientation.across(axis, new Vector3f(1, 1, 8))));
    assertClose(
        new Vector3f(0, 0, -1), localZ(QuadOrientation.across(axis, new Vector3f(1, 1, -8))));
  }

  @Test
  void across_verticalAxis_isStillAValidRotation() {
    Quaternionf q = QuadOrientation.across(new Vector3f(0, 1, 0), new Vector3f(0, 5, 0));
    assertEquals(1.0f, q.lengthSquared(), TOLERANCE);
    assertClose(new Vector3f(0, 1, 0), localZ(q));
  }

  @Test
  void flat_facesUp() {
    assertClose(new Vector3f(0, 1, 0), localZ(QuadOrientation.flat()));
  }
}
