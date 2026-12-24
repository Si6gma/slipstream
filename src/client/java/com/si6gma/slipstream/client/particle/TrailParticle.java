package com.si6gma.slipstream.client.particle;

import com.si6gma.slipstream.QuadOrientation;
import com.si6gma.slipstream.TrailPath;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * One tick's length of a wingtip trail. For its first tick it stretches to keep hold of the moving
 * glider, so there is never a gap behind the wings. After that it only curls: see {@link TrailPath}.
 */
public class TrailParticle extends SingleQuadParticle {

  /** Longest length still drawn. Beyond it the glider teleported. */
  private static final double MAX_LENGTH = 8.0;

  /** Blocks from the eye at which a trail is gone, and at which it is fully there again. */
  private static final float NEAR_GONE = 0.4f;

  private static final float NEAR_FULL = 1.0f;

  private final SpriteSet sprites;
  private Player glider;
  private int side;
  private Vec3 from = Vec3.ZERO;
  private Vec3 fromHeading = Vec3.ZERO;

  /** Where the glider got to by the end of this length, or null while it is still being flown. */
  @Nullable private Vec3 to;

  protected TrailParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
    super(level, x, y, z, sprites.first());
    this.sprites = sprites;
    this.hasPhysics = false;
    this.uvFlip = random.nextBoolean() ? UvFlip.HORIZONTAL : UvFlip.NONE;
  }

  /**
   * Starts this length at a glider's wingtip.
   *
   * @param side 1 for the right wing, -1 for the left
   * @param life ticks until it is gone
   */
  public void follow(Player glider, int side, int life) {
    this.glider = glider;
    this.side = side;
    this.from = glider.position();
    this.fromHeading = lastStep(glider);
    this.lifetime = life;
  }

  /** How far this entity moved in the tick just gone. */
  private static Vec3 lastStep(Player glider) {
    return glider.position().subtract(glider.xo, glider.yo, glider.zo);
  }

  @Override
  public void tick() {
    if (to == null) {
      // Entities tick before particles, so the glider is already a tick past the end of this one.
      to = new Vec3(glider.xo, glider.yo, glider.zo);
      glider = null;
      double length = to.distanceTo(from);
      if (length < 1.0e-3 || length > MAX_LENGTH) {
        remove();
        return;
      }
    }
    if (age++ >= lifetime) {
      remove();
      return;
    }
    setSpriteFromAge(sprites);
  }

  @Override
  public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
    Vec3 head = to != null ? to : glider.getPosition(partialTick);
    Vec3 headHeading = to != null ? to.subtract(from) : lastStep(glider);
    if (headHeading.lengthSqr() > MAX_LENGTH * MAX_LENGTH) return;

    double fromAge = age + partialTick;
    Vec3 start = TrailPath.point(from, fromHeading, side, fromAge);
    Vec3 end = TrailPath.point(head, headHeading, side, fromAge - 1.0);
    Vec3 span = end.subtract(start);
    Vec3 middle = start.add(span.scale(0.5));
    // The base class lights and culls by position.
    this.x = middle.x;
    this.y = middle.y;
    this.z = middle.z;

    Vec3 eye = camera.position();
    double along = span.lengthSqr() < 1.0e-8 ? 0.0 : eye.subtract(start).dot(span) / span.lengthSqr();
    double distance = eye.distanceTo(start.add(span.scale(Math.clamp(along, 0.0, 1.0))));
    this.alpha = Math.clamp((float) (distance - NEAR_GONE) / (NEAR_FULL - NEAR_GONE), 0.0f, 1.0f);
    this.quadSize = (float) span.length() / 2.0f;

    Vec3 toMiddle = middle.subtract(eye);
    extractRotatedQuad(
        state,
        QuadOrientation.along(span.toVector3f(), toMiddle.scale(-1.0).toVector3f()),
        (float) toMiddle.x,
        (float) toMiddle.y,
        (float) toMiddle.z,
        partialTick);
  }

  @Override
  protected Layer getLayer() {
    return Layer.TRANSLUCENT;
  }

  /** Makes trails that are not attached to anyone yet: call {@link #follow} on the result. */
  public record Factory(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {

    @Override
    public Particle createParticle(
        SimpleParticleType type,
        ClientLevel level,
        double x,
        double y,
        double z,
        double vx,
        double vy,
        double vz,
        RandomSource random) {
      return new TrailParticle(level, x, y, z, sprites);
    }
  }
}
