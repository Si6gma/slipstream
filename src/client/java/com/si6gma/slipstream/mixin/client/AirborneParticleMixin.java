package com.si6gma.slipstream.mixin.client;

import com.si6gma.slipstream.wind.Wind;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BaseAshSmokeParticle;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.FallingParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SnowflakeParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the wind carry the things light enough to be carried: smoke, ash, petals and snow. */
@Mixin({
  BaseAshSmokeParticle.class,
  CampfireSmokeParticle.class,
  FallingParticle.class,
  SnowflakeParticle.class
})
public abstract class AirborneParticleMixin extends Particle {

  protected AirborneParticleMixin(ClientLevel level, double x, double y, double z) {
    super(level, x, y, z);
  }

  @Inject(method = "tick", at = @At("RETURN"))
  private void slipstream$carryOnTheWind(CallbackInfo ci) {
    if (removed || !Wind.isBlowing()) return;
    Vec3 wind = Wind.velocityAt(x, y, z);
    // Through vanilla's own move, so it still stops at walls.
    if (wind != Vec3.ZERO) move(wind.x, wind.y, wind.z);
  }
}
