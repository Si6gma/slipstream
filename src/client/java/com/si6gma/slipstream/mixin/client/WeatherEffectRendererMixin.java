package com.si6gma.slipstream.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.si6gma.slipstream.client.WindVisuals;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {

  /** Leans each column of rain or snow into the wind. Heights are relative to the camera. */
  @WrapOperation(
      method = "prepareInstances",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(FFF)"
                      + "Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
  private VertexConsumer slipstream$leanIntoTheWind(
      VertexConsumer consumer, float x, float y, float z, Operation<VertexConsumer> original) {
    return original.call(
        consumer, x - y * WindVisuals.rainLeanX(), y, z - y * WindVisuals.rainLeanZ());
  }
}
