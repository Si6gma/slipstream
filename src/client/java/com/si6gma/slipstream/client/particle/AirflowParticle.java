package com.si6gma.slipstream.client.particle;

import com.si6gma.slipstream.QuadOrientation;
import com.si6gma.slipstream.wind.Wind;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Every custom Slipstream particle but the wing trails. {@link AirflowStyle} holds what makes them differ.
 *
 * <p>Nothing here fades out. Like vanilla's, the sprites lose pixels from frame to frame instead.
 */
public class AirflowParticle extends SingleQuadParticle {

  /** Blocks from the eye at which a quad is gone, and at which it is fully there again. */
  private static final float NEAR_GONE = 0.4f;

  private static final float NEAR_FULL = 1.0f;

  /** Hoops are flown through and span the view, so they go sooner. */
  private static final float HOOP_NEAR_SCALE = 3.0f;

  /** How far below a puff of dust to look for the block it came from. */
  private static final double DUST_PROBE_DEPTH = 0.6;

  /** How far a world colour is pulled toward white, since spray and dust are full of air. */
  private static final float LIGHTEN = 0.45f;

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
    // would throw every gust off its heading.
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
    this.sizeScale = 0.85f + random.nextFloat() * 0.3f;
    if (style.facing() == AirflowStyle.Facing.FLAT
        || style.facing() == AirflowStyle.Facing.ACROSS) {
      // Quarter turns only, so the pixels stay square to the world's own.
      this.roll = random.nextInt(4) * Mth.HALF_PI;
    }
    if (style.sprites() == AirflowStyle.Sprites.VARIANTS) setSprite(sprites.get(random));
    this.quadSize = sizeAt(0.0f);
  }

  @Override
  public void tick() {
    super.tick();
    if (this.removed) return;
    if (style == AirflowStyle.WIND_WISP) {
      Vec3 wind = Wind.velocityAt(x, y, z);
      setParticleSpeed(wind.x, wind.y, wind.z);
    }
    // Spray that has fallen back to where it came from has landed in the water.
    if (style.gravity() > 0.0f && this.y < spawnY) {
      remove();
      return;
    }
    if (style.sprites() == AirflowStyle.Sprites.FRAMES) setSpriteFromAge(sprites);
  }

  @Override
  public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
    this.quadSize = sizeAt(Math.min(1.0f, (age + partialTick) / lifetime));
    Vector3f toCamera = toCamera(camera, partialTick);
    this.alpha = nearFade(toCamera);
    if (style.facing() == AirflowStyle.Facing.CAMERA) {
      super.extract(state, camera, partialTick);
      return;
    }
    extractRotatedQuad(state, camera, orientation(toCamera), partialTick);
  }

  private Vector3f toCamera(Camera camera, float partialTick) {
    Vec3 eye = camera.position();
    return new Vector3f(
        (float) (eye.x - Mth.lerp(partialTick, xo, x)),
        (float) (eye.y - Mth.lerp(partialTick, yo, y)),
        (float) (eye.z - Mth.lerp(partialTick, zo, z)));
  }

  /** Hides quads the viewer is about to pass through, which would fill the screen for a frame. */
  private float nearFade(Vector3f toCamera) {
    float distance = toCamera.length();
    if (style.facing() == AirflowStyle.Facing.ACROSS) distance /= HOOP_NEAR_SCALE;
    return Math.clamp((distance - NEAR_GONE) / (NEAR_FULL - NEAR_GONE), 0.0f, 1.0f);
  }

  private Quaternionf orientation(Vector3f toCamera) {
    return switch (style.facing()) {
      case ALONG ->
          QuadOrientation.along(new Vector3f((float) xd, (float) yd, (float) zd), toCamera);
      case ACROSS -> QuadOrientation.across(axis, toCamera).rotateZ(roll);
      case FLAT, CAMERA -> QuadOrientation.flat().rotateZ(roll);
    };
  }

  private float sizeAt(float progress) {
    return Mth.lerp(progress, style.startSize(), style.endSize()) * sizeScale;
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
      int rgb = colourAt(level, x, y, z);
      particle.setColor(
          ((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f);
      return particle;
    }

    private int colourAt(ClientLevel level, double x, double y, double z) {
      BlockPos below = BlockPos.containing(x, y - DUST_PROBE_DEPTH, z);
      return switch (style.tint()) {
        case NONE -> WHITE;
        case WATER -> lighten(BiomeColors.getAverageWaterColor(level, below));
        case GROUND -> dustColour(level, below);
      };
    }

    private static int dustColour(ClientLevel level, BlockPos pos) {
      MapColor colour = level.getBlockState(pos).getMapColor(level, pos);
      // Skimming a lawn kicks up what is under the grass. Vanilla's own grass block bits are dirt
      // for the same reason, and green dust looks like a potion effect.
      if (colour == MapColor.GRASS || colour == MapColor.PLANT) colour = MapColor.DIRT;
      // Air and glass have no map colour.
      return colour == MapColor.NONE ? WHITE : lighten(colour.col);
    }

    private static int lighten(int rgb) {
      int out = 0;
      for (int shift = 16; shift >= 0; shift -= 8) {
        int channel = (rgb >> shift) & 0xFF;
        out |= (int) Mth.lerp(LIGHTEN, channel, 255.0f) << shift;
      }
      return out;
    }
  }
}
