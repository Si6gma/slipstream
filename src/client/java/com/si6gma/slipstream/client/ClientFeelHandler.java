package com.si6gma.slipstream.client;

import com.si6gma.slipstream.GroundEffectMath;
import com.si6gma.slipstream.GroundEffectParticles;
import com.si6gma.slipstream.GroundEffectSample;
import com.si6gma.slipstream.GroundEffectSampler;
import com.si6gma.slipstream.LocalDraftState;
import com.si6gma.slipstream.LocalGroundEffectState;
import com.si6gma.slipstream.LocalParticleSink;
import com.si6gma.slipstream.MixinHealth;
import com.si6gma.slipstream.EmissionBudget;
import com.si6gma.slipstream.Slipstream;
import com.si6gma.slipstream.SlipstreamConfig;
import com.si6gma.slipstream.draft.CameraAssistMath;
import com.si6gma.slipstream.draft.DraftQuery;
import com.si6gma.slipstream.draft.DraftingMath;
import com.si6gma.slipstream.draft.DraftScan;
import com.si6gma.slipstream.draft.WakeTrackers;
import com.si6gma.slipstream.wind.Wind;
import com.si6gma.slipstream.network.ServerConfigOverride;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;

/**
 * End of client tick: smooths the FOV kick, keeps the wind loop alive, and for every gliding
 * player in range plays surface sounds and, on servers without the mod, renders particles.
 */
public final class ClientFeelHandler {

  private static final double RANGE_SQ = 64.0 * 64.0;
  private static final RandomSource RANDOM = RandomSource.create();
  private static final double DRAFT_ENTRY_THRESHOLD = 0.25;

  /**
   * Ticks of flight ahead that your own spray and dust start. They appear a tick late, so without
   * this they would always be behind you rather than under you.
   */
  private static final double OWN_LEAD_TICKS = 2.0;

  private static float fovKick;
  private static GroundEffectWindSound wind;
  private static boolean wasDrafting;
  /** Where we left the view last tick, so any further change is the player's own. NaN = idle. */
  private static float assistedYaw = Float.NaN;
  private static float assistedPitch = Float.NaN;
  /** How much of the view the assist currently owns, in [0, 1]. */
  private static double assistAuthority = 1.0;
  private static final double AIM_LOOKAHEAD_BLOCKS = 8.0;
  /** A rocket boosting a player rides with them, so it is always within about a block. */
  private static final double FIREWORK_ATTACH_RANGE_SQ = 2.0 * 2.0;

  private ClientFeelHandler() {}

  public static void register() {
    ClientTickEvents.END_CLIENT_TICK.register(ClientFeelHandler::tick);
  }

  /** Smoothed FOV widening fraction, read by the FOV mixin. */
  public static float fovKick() {
    return fovKick;
  }

  private static void tick(Minecraft client) {
    LocalPlayer local = client.player;
    ClientLevel level = client.level;
    if (local == null || level == null) {
      fovKick = 0.0f;
      LocalGroundEffectState.clear();
      LocalDraftState.clear();
      wasDrafting = false;
      resetCameraAssist();
      MixinHealth.reset();
      WakeTrackers.client().clear();
      Wind.clear();
      return;
    }

    SlipstreamConfig cfg = ServerConfigOverride.get();

    // A movement mod cancelling travel at HEAD stops our physics without stopping our particles,
    // so the player sees wakes and feels nothing. Say so once rather than leaving them with a
    // clean log and a mod quietly doing half its job.
    if (local.isFallFlying() && MixinHealth.shouldWarn(local.tickCount)) {
      Slipstream.LOGGER.warn(
          "Slipstream's physics injection has not run for two seconds of gliding. Another "
              + "movement mod is most likely cancelling LivingEntity.travel before it reaches "
              + "us. Wakes and particles will still appear, but no force is being applied.");
    }

    // Only where nobody else is affected: on a server the lift would be an unfair advantage.
    if (cfg.windEnabled && ServerConfigOverride.isSingleplayer()) {
      Wind.tick(level, local.position());
    } else {
      Wind.clear();
    }
    WindVisuals.tick(level, local, RANDOM, cfg.particlesEnabled);

    double target =
        cfg.fovKickEnabled && ServerConfigOverride.isBoostAllowed()
            ? GroundEffectMath.fovKickTarget(
                cfg.fovKickStrength,
                LocalGroundEffectState.proximity(),
                LocalGroundEffectState.speedRatio())
            : 0.0;
    fovKick = (float) GroundEffectMath.smooth(fovKick, target, 0.1);

    startWindIfNeeded(client, local, cfg);

    // Everyone with the mod draws every glider for themselves. Waiting for a server to send them
    // meant your own arrived a round trip late, by when you had flown past them.
    boolean serverHasMod = ServerConfigOverride.isActive() || client.hasSingleplayerServer();
    boolean localParticles =
        cfg.particlesEnabled && (serverHasMod || cfg.clientParticlesOnVanillaServers);
    LocalParticleSink sink = localParticles ? new LocalParticleSink(level, RANDOM) : null;
    Vec3 eye = local.position();

    // A rocket that is boosting someone rides along with them, so anything this close to a
    // glider is almost certainly theirs. Cheaper and far less brittle than reaching into the
    // entity's private attachment field through an accessor mixin, and a rocket that merely
    // flies past this close leaves one over strong wake sample, which nobody will notice.
    List<FireworkRocketEntity> rockets = new ArrayList<>();
    for (Entity entity : level.entitiesForRendering()) {
      if (entity instanceof FireworkRocketEntity rocket) rockets.add(rocket);
    }

    // Nearest first, so the budget below spends itself on the gliders the player is actually
    // looking at. Wakes are still recorded for every one of them; only the presentation thins.
    List<Player> gliders = new ArrayList<>();
    for (Player p : level.players()) {
      if (!p.isFallFlying()) continue;
      if (p.position().distanceToSqr(eye) > RANGE_SQ) continue;
      gliders.add(p);
    }
    gliders.sort(Comparator.comparingDouble(p -> p.position().distanceToSqr(eye)));

    int rank = -1;
    for (Player p : gliders) {
      rank++;

      // Reported velocity still decides whether a glider is moving fast enough to leave a wake at
      // all, but it no longer says which way that wake points. For a remote player it is a multi
      // tick lerp toward an already stale broadcast, so through a turn it lags the path by several
      // blocks. The heading is derived from the recorded positions instead.
      Vec3 v = p.getDeltaMovement();
      double wakeSpeed = Math.sqrt(v.x * v.x + v.z * v.z);
      boolean leavesWake = wakeSpeed >= cfg.effectSpeedThreshold * cfg.maxSpeedBlocksPerTick;
      if (leavesWake) {
        WakeTrackers.client()
            .record(
                p.getUUID(),
                p.position(),
                wakeSpeed,
                local.tickCount,
                boostedByFirework(rockets, p) ? DraftingMath.FIREWORK_WAKE_BOOST : 1.0,
                cfg);
      }

      // Cosmetic only: this setting hides other players' effects, it must never disable drafting,
      // so it is applied after the wake above has already been recorded.
      boolean remote = p != local;
      if (remote && !cfg.remotePlayerParticles) continue;

      if (leavesWake && localParticles && cfg.draftParticlesEnabled) {
        DraftVisuals.drawTrails(p, cfg.wakeLifetimeTicks);
      }

      GroundEffectSample s = ((GroundEffectSampler) p).slipstream$sample(cfg);
      if (s == null) continue;
      Vec3 pos = p.position();

      // A sound cannot be played fractionally, and exhausting the channel pool makes the mixer
      // drop sounds that are not necessarily ours, so this is a hard count rather than a thin.
      if (cfg.soundsEnabled && EmissionBudget.allowSound(rank)) {
        playSurfaceSounds(level, p, s, cfg, pos);
      }
      if (sink != null && RANDOM.nextDouble() < EmissionBudget.viewerShare(rank)) {
        boolean firstPerson = client.options.getCameraType().isFirstPerson();
        Vec3 surfacePos = remote ? pos : beneathOwnFlight(level, s, pos);
        GroundEffectParticles.emit(s, cfg, p.tickCount, RANDOM, surfacePos, sink);
        if (!remote && firstPerson && leavesWake) {
          DraftVisuals.drawSkimWind(level, local, s.proximity());
        }
      }
    }

    WakeTrackers.client().prune(local.tickCount, cfg);

    // The same search the flight code runs, so what is drawn is always what is being boosted.
    DraftScan.Target draftTarget =
        DraftScan.strongest(
            level.players(),
            local,
            local.position(),
            WakeTrackers.client(),
            local.tickCount,
            RANGE_SQ,
            cfg);
    UUID draftedLeader = draftTarget == null ? null : draftTarget.leaderId();
    DraftQuery draftedQuery = draftTarget == null ? null : draftTarget.query();
    // Any draft at all gets a visual, because the flight code applies force at any strength above
    // zero and an unexplained sideways shove is worse than a faint cue. The entry sound keeps a
    // threshold so it does not chirp every time you clip the edge of someone's wake.
    boolean drafting = draftedQuery != null;
    // Recorded for the debug overlay from the one search the flight code also uses, so the screen
    // a player screenshots can never disagree with the forces they felt.
    LocalDraftState.set(
        drafting ? draftedQuery.strength() : 0.0,
        drafting ? leaderName(level, draftedLeader) : null);
    boolean worthAnnouncing = drafting && draftedQuery.strength() > DRAFT_ENTRY_THRESHOLD;

    if (drafting && cfg.particlesEnabled && cfg.draftParticlesEnabled) {
      DraftVisuals.drawRings(
          level, cfg, WakeTrackers.client().trailFor(draftedLeader), local.tickCount);
      DraftVisuals.drawDraftStrength(level, local, draftedQuery);
    }

    if (drafting) {
      assistCamera(local, draftedQuery, cfg);
    } else {
      resetCameraAssist();
    }

    if (worthAnnouncing && !wasDrafting && cfg.soundsEnabled) {
      level.playLocalSound(
          local.getX(),
          local.getY(),
          local.getZ(),
          SoundEvents.PLAYER_ATTACK_SWEEP,
          SoundSource.PLAYERS,
          (float) (0.35 * cfg.soundVolume),
          1.6f,
          false);
    }
    wasDrafting = worthAnnouncing;
  }

  /** Where your own spray and dust start, unless the surface just ahead is a different one. */
  private static Vec3 beneathOwnFlight(ClientLevel level, GroundEffectSample s, Vec3 pos) {
    Vec3 ahead = pos.add(s.travelDir().scale(s.hSpeed() * OWN_LEAD_TICKS));
    BlockPos surface = BlockPos.containing(ahead.x, s.surfaceY() - 0.1, ahead.z);
    return level.getBlockState(surface).is(s.surfaceBlock().getBlock()) ? ahead : pos;
  }

  /** Whether one of these rockets is riding along with this glider, boosting them. */
  private static boolean boostedByFirework(List<FireworkRocketEntity> rockets, Player p) {
    for (FireworkRocketEntity rocket : rockets) {
      if (rocket.position().distanceToSqr(p.position()) <= FIREWORK_ATTACH_RANGE_SQ) return true;
    }
    return false;
  }

  /** Display name of a tracked player, or null when they are no longer in the level. */
  private static String leaderName(ClientLevel level, UUID id) {
    if (id == null) return null;
    for (Player p : level.players()) {
      if (p.getUUID().equals(id)) return p.getName().getString();
    }
    return null;
  }

  /**
   * Eases the player's view toward the wake ahead of them while drafting.
   *
   * <p>This exists because the pull moves your position but not your aim, and elytra flight is
   * steered by where you look. Without it, following a leader through a turn means the wake
   * direction changes while your view lags behind, the look divergence grows, and the pull
   * releases even though you never meant to leave. Assisting the view keeps that release honest
   * and makes the slipstream carry you rather than merely shove you sideways.
   *
   * <p>It aims at a point further along the wake rather than at the wake's heading, so climbs and
   * dives are followed as well as turns.
   *
   * <p>Both axes yield. Any view movement beyond the nudge we last applied is read as steering on
   * either yaw or pitch, and it buys back authority in proportion: a small correction leaves the
   * assist mostly intact, a real steer switches it off outright. Authority is surrendered on the
   * tick the hand moves and returned over about a second, so holding a turn is a clean handover
   * rather than the alternating stand down and full strength snap back this used to do. See
   * {@link CameraAssistMath} for the rule and its tests.
   */
  private static void assistCamera(LocalPlayer local, DraftQuery query, SlipstreamConfig cfg) {
    if (!cfg.draftCameraAssist || cfg.draftCameraAssistStrength <= 0.0) {
      resetCameraAssist();
      return;
    }

    // Whatever the view moved beyond where we left it is the player steering, on either axis. A
    // nudge costs the assist some of its authority and a real steer costs all of it, so there is
    // a handover rather than a fight.
    if (!Float.isNaN(assistedYaw) && !Float.isNaN(assistedPitch)) {
      double input =
          CameraAssistMath.playerInputDeg(
              local.getYRot(), assistedYaw, local.getXRot(), assistedPitch);
      assistAuthority =
          CameraAssistMath.nextAuthority(
              assistAuthority,
              CameraAssistMath.yieldTarget(input),
              CameraAssistMath.AUTHORITY_RECOVERY_PER_TICK);
    }

    Vec3 target = query.point().add(query.wakeHeading().scale(AIM_LOOKAHEAD_BLOCKS));
    Vec3 toTarget = target.subtract(local.getEyePosition());
    double horizontal = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
    if (horizontal < 1.0e-4) {
      resetCameraAssist();
      return;
    }

    float rate =
        (float)
            CameraAssistMath.assistRate(
                cfg.draftCameraAssistStrength, query.strength(), assistAuthority);
    if (rate <= 0.0f) {
      // Yielded completely: touch neither axis, and resync to where the player put the view so
      // next tick measures their movement rather than a stale nudge of ours.
      assistedYaw = local.getYRot();
      assistedPitch = local.getXRot();
      return;
    }

    float targetYaw = (float) Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z));
    float targetPitch = (float) Math.toDegrees(-Math.atan2(toTarget.y, horizontal));

    float yaw = local.getYRot() + Mth.wrapDegrees(targetYaw - local.getYRot()) * rate;
    float pitch =
        Math.clamp(local.getXRot() + (targetPitch - local.getXRot()) * rate, -90.0f, 90.0f);
    local.setYRot(yaw);
    local.setXRot(pitch);
    assistedYaw = yaw;
    assistedPitch = pitch;
  }

  /** Forgets the view the assist was steering and hands it back at full authority next time. */
  private static void resetCameraAssist() {
    assistedYaw = Float.NaN;
    assistedPitch = Float.NaN;
    assistAuthority = 1.0;
  }

  private static void playSurfaceSounds(
      ClientLevel level, Player p, GroundEffectSample s, SlipstreamConfig cfg, Vec3 pos) {
    if (s.isWater() && s.distToSurface() <= cfg.waterSprayHeightBlocks) {
      if (p.tickCount % 6 != 0) return;
      double waterProximity = 1.0 - s.distToSurface() / cfg.waterSprayHeightBlocks;
      float volume =
          (float)
              GroundEffectMath.wakeVolume(
                  waterProximity,
                  GroundEffectMath.speedRatio(s.hSpeed(), cfg.maxSpeedBlocksPerTick),
                  cfg.soundVolume);
      float pitch = 1.1f + RANDOM.nextFloat() * 0.2f;
      level.playLocalSound(
          pos.x - s.travelDir().x,
          s.surfaceY(),
          pos.z - s.travelDir().z,
          SoundEvents.PLAYER_SWIM,
          SoundSource.PLAYERS,
          volume,
          pitch,
          false);
    } else if (!s.isWater() && !s.surfaceBlock().isAir() && s.proximity() > 0.6) {
      if (p.tickCount % 4 != 0) return;
      float volume = (float) GroundEffectMath.skimVolume(s.proximity(), cfg.soundVolume);
      float pitch = 0.8f + RANDOM.nextFloat() * 0.2f;
      s.surfaceBlock()
          .getSounds(level)
          .stepSound()
          .ifPresent(
              step ->
                  level.playLocalSound(
                      pos.x,
                      s.surfaceY(),
                      pos.z,
                      step.value(),
                      SoundSource.BLOCKS,
                      volume,
                      pitch,
                      false));
    }
  }

  private static void startWindIfNeeded(Minecraft client, LocalPlayer local, SlipstreamConfig cfg) {
    if (!cfg.soundsEnabled || !local.isFallFlying() || LocalGroundEffectState.proximity() <= 0.0) {
      return;
    }
    if (wind == null || !client.getSoundManager().isActive(wind)) {
      wind = new GroundEffectWindSound(local);
      client.getSoundManager().play(wind);
    }
  }
}
