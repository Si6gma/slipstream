package com.si6gma.slipstream.client;

import com.si6gma.slipstream.ModParticles;
import com.si6gma.slipstream.Slipstream;
import com.si6gma.slipstream.client.ghost.GhostCommands;
import com.si6gma.slipstream.client.ghost.GhostRace;
import com.si6gma.slipstream.client.particle.AirflowParticle;
import com.si6gma.slipstream.client.particle.AirflowStyle;
import com.si6gma.slipstream.client.particle.TrailParticle;
import com.si6gma.slipstream.network.HelloPayload;
import com.si6gma.slipstream.network.ServerConfigOverride;
import com.si6gma.slipstream.network.ServerConfigPayload;
import com.si6gma.slipstream.network.SlipstreamProtocol;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;

public class SlipstreamClient implements ClientModInitializer {

  @Override
  public void onInitializeClient() {
    ParticleProviderRegistry.getInstance()
        .register(ModParticles.wakeTrail(), TrailParticle.Factory::new);
    registerParticle(ModParticles.draftActive(), AirflowStyle.GUST_LINE);
    registerParticle(ModParticles.wakeRing(), AirflowStyle.WAKE_RING);
    registerParticle(ModParticles.waterSpray(), AirflowStyle.WATER_SPRAY);
    registerParticle(ModParticles.waterRipple(), AirflowStyle.WATER_RIPPLE);
    registerParticle(ModParticles.sprayMist(), AirflowStyle.SPRAY_MIST);
    registerParticle(ModParticles.surfaceDust(), AirflowStyle.SURFACE_DUST);

    // Apply server config when received from either a Fabric server or the Paper
    // plugin.
    // Both send the same wire format: 6 big-endian doubles on channel
    // slipstream:server_config.
    ClientPlayNetworking.registerGlobalReceiver(
        ServerConfigPayload.TYPE,
        (payload, context) -> {
          // A payload we could not read grants nothing. Applying it would hand out boost
          // permission carrying whatever garbage survived decoding.
          if (!payload.isValid()) return;
          ServerConfigOverride.apply(
                payload.effectHeight(),
                payload.acceleration(),
                payload.maxSpeed(),
                payload.waterSprayHeight(),
                payload.liftStrength(),
                payload.effectSpeedThreshold(),
                payload.draft());
        });

    // Track singleplayer state so the mixin knows whether local boost is allowed, and tell the
    // server which protocol we speak so it can decide whether to send the config payload back.
    ClientPlayConnectionEvents.JOIN.register(
        (handler, sender, client) -> {
          ServerConfigOverride.setSingleplayer(
              client.hasSingleplayerServer() && !client.getSingleplayerServer().isPublished());
          // Only speak to a server that said it can listen. Sending regardless makes every
          // proxy in front of a vanilla server log an unknown channel on every join.
          if (ClientPlayNetworking.canSend(HelloPayload.TYPE)) {
            ClientPlayNetworking.send(new HelloPayload(SlipstreamProtocol.VERSION, modVersion()));
          }
        });

    // Revert to local config on disconnect (singleplayer uses local config)
    ClientPlayConnectionEvents.DISCONNECT.register(
        (handler, client) -> {
          ServerConfigOverride.clear();
          ServerConfigOverride.setSingleplayer(false);
        });

    ClientFeelHandler.register();
    SlipstreamDebugHud.register();
    GhostRace.register();

    // A client command, not a server one: everything it reports is client state, so it has to
    // work on a vanilla server, which is exactly where "it doesn't work" gets reported from.
    ClientCommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess) ->
            dispatcher.register(
                ClientCommands.literal("slipstream")
                    .then(GhostCommands.build())
                    .then(
                        ClientCommands.literal("debug")
                            .executes(
                                context -> {
                                  boolean on = SlipstreamDebugHud.toggle();
                                  context
                                      .getSource()
                                      .sendFeedback(
                                          Component.literal(
                                              "Slipstream debug overlay " + (on ? "on" : "off")));
                                  return 1;
                                }))));
  }

  private static void registerParticle(SimpleParticleType type, AirflowStyle style) {
    ParticleProviderRegistry.getInstance()
        .register(type, sprites -> new AirflowParticle.Factory(sprites, style));
  }

  /** Display only, sent alongside the protocol version so logs and messages name a version. */
  private static String modVersion() {
    return FabricLoader.getInstance()
        .getModContainer(Slipstream.MOD_ID)
        .map(container -> container.getMetadata().getVersion().getFriendlyString())
        .orElse("unknown");
  }
}
