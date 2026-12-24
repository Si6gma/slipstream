package com.si6gma.slipstream.client.particle;

import com.si6gma.slipstream.QuadOrientation;
import com.si6gma.slipstream.TrailPath;
import com.si6gma.slipstream.WingTips;
import net.minecraft.client.Camera;
import net.minecraft.client.entity.ClientAvatarEntity;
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

/**
 * One piece of a wingtip trail, covering a tick of flight. Pieces pop into being behind the wings one
 * after another, then curl and crumble where they are: see {@link TrailPath}.
 */
public class TrailParticle extends SingleQuadParticle {

  /** Longest length still drawn. Beyond it the glider teleported. */
  private static final double MAX_LENGTH = 8.0;

  /** Pieces show up a tick after they are laid, so they start a little ahead to stay near the wings. */
  private static final double LEAD_TICKS = 0.25;

  /** Blocks from the eye at which a trail is gone, and at which it is fully there again. */
  private static final float NEAR_GONE = 0.4f;

  private static final float NEAR_FULL = 1.0f;

  private final SpriteSet sprites;
  private Vec3 heading = Vec3.ZERO;
  private Vec3 from = Vec3.ZERO;
  private Vec3 fromOther = Vec3.ZERO;
  private Vec3 to = Vec3.ZERO;
  private Vec3 toOther = Vec3.ZERO;

  protected TrailParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
    super(level, x, y, z, sprites.first());
    this.sprites = sprites;
    this.hasPhysics = false;
    this.uvFlip = random.nextBoolean() ? UvFlip.HORIZONTAL : UvFlip.NONE;
  }

  /**
   * Lays this piece along the stretch one of a glider's wingtips covered in the tick just gone.
   *
   * @param life ticks until it is gone
   */
  public void lay(Player glider, boolean rightWing, int life) {
    Vec3 before = new Vec3(glider.xo, glider.yo, glider.zo);
    Vec3 step = glider.position().subtract(before);
    double length = step.length();
    if (length < 1.0e-3 || length > MAX_LENGTH) {
      remove();
      return;
    }
    Vec3 oldVelocity =
        ((ClientAvatarEntity) glider).avatarState().deltaMovementOnPreviousTick();
    WingTips old = WingTips.of(glider, oldVelocity, 0.0f);
    WingTips now = WingTips.of(glider, glider.getDeltaMovement(), 1.0f);
    Vec3 start = before.add(step.scale(LEAD_TICKS));
    Vec3 end = start.add(step);
    this.heading = step;
    this.from = start.add(rightWing ? old.right() : old.left());
    this.fromOther = start.add(rightWing ? old.left() : old.right());
    this.to = end.add(rightWing ? now.right() : now.left());
    this.toOther = end.add(rightWing ? now.left() : now.right());
    this.lifetime = life;
  }

  @Override
  public void tick() {
    if (age++ >= lifetime) {
      remove();
      return;
    }
    setSpriteFromAge(sprites);
  }

  @Override
  public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
    double toAge = age + partialTick;
    Vec3 start = TrailPath.point(from, fromOther, heading, toAge + 1.0);
    Vec3 end = TrailPath.point(to, toOther, heading, toAge);
    Vec3 span = end.subtract(start);
    Vec3 middle = start.add(span.scale(0.5));
    // The base class lights and culls by position.
    this.x = middle.x;
    this.y = middle.y;
    this.z = middle.z;

    Vec3 eye = camera.position();
    double along = eye.subtract(start).dot(span) / span.lengthSqr();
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

  /** Makes trails that are not laid anywhere yet: call {@link #lay} on the result. */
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
