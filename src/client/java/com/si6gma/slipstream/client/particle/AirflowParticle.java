package com.si6gma.slipstream.client.particle;

import com.si6gma.slipstream.QuadOrientation;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Every custom Slipstream particle. {@link AirflowStyle} holds what makes them differ. */
public class AirflowParticle extends SingleQuadParticle {

  /** Share of life spent fading in, so nothing pops into view. */
  private static final float FADE_IN = 0.12f;

  /** Share of life after which it starts fading out. */
  private static final float FADE_OUT_FROM = 0.45f;

  /** Ribbon half length limits in blocks, so a lag spike or a near stop cannot draw a silly one. */
  private static final float MIN_RIBBON = 0.4f;

  private static final float MAX_RIBBON = 5.0f;

  /** Blocks from the eye at which a quad is gone, and at which it is fully there again. */
  private static final float NEAR_GONE = 1.0f;

  private static final float NEAR_FULL = 4.5f;

  /** How far below a dust puff to look for the block it came from. */
  private static final double DUST_PROBE_DEPTH = 0.6;

  /** How far dust is pulled toward white, since map colours are too heavy for airborne dust. */
  private static final float DUST_LIGHTEN = 0.50f;

  private static final int WHITE = 0xFFFFFF;

  private final SpriteSet sprites;
  private final AirflowStyle style;
  private final Vector3f axis;
  private final float sizeScale;
  private final double spawnY;

  protected AirflowParticle(
      ClientLevel level,
      double x,
      double y,
      double z,
      double vx,
      double vy,
      double vz,
      SpriteSet sprites,
      AirflowStyle style) {
    // Not the constructor that takes a velocity: vanilla adds random scatter in that one, which
    // would throw every ribbon and streak off its heading.
    super(level, x, y, z, sprites.first());
    this.sprites = sprites;
    this.style = style;
    this.axis = new Vector3f((float) vx, (float) vy, (float) vz);
    this.xd = vx * style.motion();
    this.yd = vy * style.motion();
    this.zd = vz * style.motion();
    this.gravity = style.gravity();
    this.friction = style.friction();
    this.hasPhysics = false;
    this.spawnY = y;
    this.lifetime = style.life() + random.nextInt(style.lifeSpread());
    if (style.facing() == AirflowStyle.Facing.RIBBON) {
      this.sizeScale = axis.length();
      // Mirroring half of them hides that every length of ribbon is the same drawing.
      this.uvFlip = random.nextBoolean() ? UvFlip.VERTICAL : UvFlip.NONE;
    } else {
      this.sizeScale = 0.8f + random.nextFloat() * 0.4f;
      this.roll = random.nextFloat() * Mth.TWO_PI;
    }
    this.oRoll = this.roll;
    if (style.sprites() == AirflowStyle.Sprites.VARIANTS) setSprite(sprites.get(random));
    tint(style.rgb());
    this.alpha = 0.0f;
    this.quadSize = sizeAt(0.0f);
  }

  /** Recolours this particle, 0xRRGGBB. */
  public final void tint(int rgb) {
    setColor(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f);
  }

  @Override
  public void tick() {
    super.tick();
    if (this.removed) return;
    // Spray that has fallen back to where it came from has landed in the water.
    if (style.gravity() > 0.0f && this.y < spawnY) {
      remove();
      return;
    }
    this.oRoll = this.roll;
    this.roll += style.spin();
    if (style.sprites() == AirflowStyle.Sprites.FRAMES) setSpriteFromAge(sprites);
  }

  @Override
  public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
    float progress = Math.min(1.0f, (age + partialTick) / lifetime);
    this.alpha = style.alpha() * fade(progress);
    this.quadSize = sizeAt(progress);
    if (style.facing() == AirflowStyle.Facing.CAMERA) {
      super.extract(state, camera, partialTick);
      return;
    }
    Vector3f toCamera = toCamera(camera, partialTick);
    this.alpha *= nearFade(toCamera);
    extractRotatedQuad(state, camera, orientation(toCamera, partialTick), partialTick);
  }

  private Vector3f toCamera(Camera camera, float partialTick) {
    Vec3 eye = camera.position();
    return new Vector3f(
        (float) (eye.x - Mth.lerp(partialTick, xo, x)),
        (float) (eye.y - Mth.lerp(partialTick, yo, y)),
        (float) (eye.z - Mth.lerp(partialTick, zo, z)));
  }

  /** Thins quads the viewer is about to fly through, which up close are just big flat pixels. */
  private float nearFade(Vector3f toCamera) {
    float distance = toCamera.length();
    if (style.facing() == AirflowStyle.Facing.RIBBON && sizeScale > 0.0f) {
      // Long enough that its middle can be far away while one end is in your face.
      float along = Math.clamp(toCamera.dot(axis) / sizeScale, -quadSize, quadSize);
      distance = new Vector3f(axis).mul(along / sizeScale).distance(toCamera);
    }
    return Math.clamp((distance - NEAR_GONE) / (NEAR_FULL - NEAR_GONE), 0.0f, 1.0f);
  }

  private Quaternionf orientation(Vector3f toCamera, float partialTick) {
    float spun = Mth.lerp(partialTick, oRoll, roll);
    return switch (style.facing()) {
      case RIBBON -> QuadOrientation.along(axis, toCamera);
      // Follows the live velocity, so a droplet noses over as it falls.
      case ALONG ->
          QuadOrientation.along(new Vector3f((float) xd, (float) yd, (float) zd), toCamera);
      case ACROSS -> QuadOrientation.across(axis, toCamera).rotateZ(spun);
      case FLAT, CAMERA -> QuadOrientation.flat().rotateZ(spun);
    };
  }

  private float sizeAt(float progress) {
    float size = Mth.lerp(progress, style.startSize(), style.endSize()) * sizeScale;
    return style.facing() == AirflowStyle.Facing.RIBBON
        ? Math.clamp(size, MIN_RIBBON, MAX_RIBBON)
        : size;
  }

  private static float fade(float progress) {
    if (progress < FADE_IN) return progress / FADE_IN;
    if (progress < FADE_OUT_FROM) return 1.0f;
    float out = (progress - FADE_OUT_FROM) / (1.0f - FADE_OUT_FROM);
    return 1.0f - out * out;
  }

  @Override
  protected int getLightCoords(float partialTick) {
    return style.glows() ? LightCoordsUtil.FULL_BRIGHT : super.getLightCoords(partialTick);
  }

  @Override
  protected Layer getLayer() {
    return Layer.TRANSLUCENT;
  }

  /** One factory per registered type, each carrying the style that type should look like. */
  public record Factory(SpriteSet sprites, AirflowStyle style)
      implements ParticleProvider<SimpleParticleType> {

    @Override
    @Nullable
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
      AirflowParticle particle = new AirflowParticle(level, x, y, z, vx, vy, vz, sprites, style);
      if (style == AirflowStyle.SURFACE_DUST) {
        particle.tint(dustColour(level, BlockPos.containing(x, y - DUST_PROBE_DEPTH, z)));
      }
      return particle;
    }

    private static int dustColour(ClientLevel level, BlockPos pos) {
      int colour = level.getBlockState(pos).getMapColor(level, pos).col;
      // Air and glass have no map colour.
      return colour == 0 ? WHITE : lighten(colour);
    }

    private static int lighten(int rgb) {
      int out = 0;
      for (int shift = 16; shift >= 0; shift -= 8) {
        int channel = (rgb >> shift) & 0xFF;
        out |= (int) Mth.lerp(DUST_LIGHTEN, channel, 255.0f) << shift;
      }
      return out;
    }
  }
}
