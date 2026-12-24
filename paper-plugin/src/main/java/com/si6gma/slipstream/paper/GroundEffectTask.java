package com.si6gma.slipstream.paper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.si6gma.slipstream.paper.apollo.ClientFeedback;

public class GroundEffectTask extends BukkitRunnable implements Listener {

  /** Blocks, matching how far vanilla sends an ordinary particle. */
  private static final double PARTICLE_RANGE = 32.0;

  private final SlipstreamPlugin plugin;
  private final ClientFeedback feedback;
  private double effectHeight;
  private double waterSprayHeight;
  private double effectSpeedThreshold;
  private double maxSpeed;
  private double acceleration;
  private double liftStrength;
  private boolean serverAuthoritative;
  private boolean particlesEnabled;
  private Set<String> disabledWorlds;
  private final Random random = new Random();

  // Only iterate actively-gliding players instead of all online players
  private final Set<UUID> glidingPlayers = Collections.synchronizedSet(new HashSet<>());
  private final Set<UUID> feedbackActive = new HashSet<>();

  // Per-player raycast cache avoids a full DDA traversal every tick
  private final Map<UUID, CachedHit> hitCache = new HashMap<>();

  // Latest server side draft estimate per glider, read by the durability listener.
  private final Map<UUID, Double> draftStrength = new HashMap<>();

  public GroundEffectTask(SlipstreamPlugin plugin, ClientFeedback feedback) {
    this.plugin = plugin;
    this.feedback = feedback;
    reload();
  }

  public void reload() {
    effectHeight = plugin.getConfig().getDouble("effect-height", 20.0);
    waterSprayHeight = plugin.getConfig().getDouble("water-spray-height", 5.0);
    effectSpeedThreshold = plugin.getConfig().getDouble("effect-speed-threshold", 0.3);
    maxSpeed = plugin.getConfig().getDouble("max-speed", 1.5);
    acceleration = plugin.getConfig().getDouble("acceleration", 0.005);
    liftStrength = plugin.getConfig().getDouble("lift-strength", 0.6);
    serverAuthoritative = plugin.getConfig().getBoolean("server-authoritative", true);
    particlesEnabled = plugin.getConfig().getBoolean("particles-enabled", true);
    disabledWorlds = new HashSet<>(plugin.getConfig().getStringList("disabled-worlds"));
  }

  private void endFeedback(UUID id) {
    if (feedbackActive.remove(id)) {
      feedback.effectEnded(id);
    }
  }

  @EventHandler
  public void onToggleGlide(EntityToggleGlideEvent e) {
    if (!(e.getEntity() instanceof Player player)) return;
    if (e.isGliding()) {
      glidingPlayers.add(player.getUniqueId());
    } else {
      glidingPlayers.remove(player.getUniqueId());
      hitCache.remove(player.getUniqueId());
      endFeedback(player.getUniqueId());
    }
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent e) {
    UUID id = e.getPlayer().getUniqueId();
    glidingPlayers.remove(id);
    hitCache.remove(id);
    feedback.playerGone(id);
  }

  @Override
  public void run() {
    if (!plugin.isEffectEnabled()) {
      for (UUID id : feedbackActive.toArray(new UUID[0])) {
        endFeedback(id);
      }
      return;
    }
    for (UUID id : glidingPlayers.toArray(new UUID[glidingPlayers.size()])) {
      Player player = Bukkit.getPlayer(id);
      if (player != null && player.isOnline() && player.isGliding()) {
        processPlayer(player);
      } else {
        glidingPlayers.remove(id);
        hitCache.remove(id);
        draftStrength.remove(id);
        endFeedback(id);
      }
    }
  }

  /** Latest draft estimate for this player, 0 when they are not behind anyone. */
  double draftStrengthFor(UUID id) {
    Double value = draftStrength.get(id);
    return value == null ? 0.0 : value;
  }

  /**
   * Whether this glider is sitting in another glider's wake, and how squarely. An approximation,
   * because the server has no wake trails; see {@link DraftEstimate}.
   */
  private double estimateDraft(Player player, Vector vel, double hSpeed) {
    double fx = vel.getX() / hSpeed;
    double fz = vel.getZ() / hSpeed;
    double best = 0.0;
    for (UUID otherId : glidingPlayers) {
      if (otherId.equals(player.getUniqueId())) continue;
      Player other = Bukkit.getPlayer(otherId);
      if (other == null || !other.isOnline() || !other.isGliding()) continue;
      if (!other.getWorld().equals(player.getWorld())) continue;

      double dx = other.getLocation().getX() - player.getLocation().getX();
      double dz = other.getLocation().getZ() - player.getLocation().getZ();
      double distance = Math.sqrt(dx * dx + dz * dz);
      if (distance <= 0.0 || distance >= DraftEstimate.RANGE) continue;

      Vector otherVel = other.getVelocity();
      double otherH = Math.sqrt(otherVel.getX() * otherVel.getX() + otherVel.getZ() * otherVel.getZ());
      if (otherH <= 1.0e-4) continue;

      double alignment = (dx / distance) * fx + (dz / distance) * fz;
      double agreement = (otherVel.getX() / otherH) * fx + (otherVel.getZ() / otherH) * fz;
      best = Math.max(best, DraftEstimate.strength(distance, alignment, agreement));
    }
    return best;
  }

  private void processPlayer(Player player) {
    if (disabledWorlds.contains(player.getWorld().getName()) || player.isUnderWater() || player.isInLava()) {
      endFeedback(player.getUniqueId());
      return;
    }
    Vector vel = player.getVelocity();
    double hSpeedSq = vel.getX() * vel.getX() + vel.getZ() * vel.getZ();
    if (hSpeedSq < 0.0025) {
      endFeedback(player.getUniqueId());
      return;
    }

    double hSpeed = Math.sqrt(hSpeedSq);
    draftStrength.put(player.getUniqueId(), estimateDraft(player, vel, hSpeed));
    Location pos = player.getLocation();
    World world = pos.getWorld();

    // O(1) heightmap pre-check before doing any raycast
    int heightmapY = world.getHighestBlockYAt(pos.getBlockX(), pos.getBlockZ());
    UUID id = player.getUniqueId();
    if (pos.getY() - heightmapY > effectHeight) {
      endFeedback(id);
      return;
    }

    // Raycast cache: reuse hit if player hasn't moved > 1 block and cache < 3 ticks
    // old
    CachedHit cached = hitCache.get(id);
    long tick = plugin.getServer().getCurrentTick();

    if (cached == null
        || tick - cached.tick() > 3
        || cached.pos().distanceSquared(pos.toVector()) > 1.0) {
      RayTraceResult result =
          world.rayTraceBlocks(
              pos, new Vector(0, -1, 0), effectHeight, FluidCollisionMode.ALWAYS, true);
      cached = new CachedHit(result, pos.toVector(), tick);
      hitCache.put(id, cached);
    }

    if (cached.result() == null || cached.result().getHitBlock() == null) {
      endFeedback(id);
      return;
    }

    Location hitLoc = Objects.requireNonNull(cached.result().getHitPosition()).toLocation(world);
    double distToSurface = pos.getY() - hitLoc.getY();
    if (distToSurface <= 0 || distToSurface >= effectHeight) {
      endFeedback(id);
      return;
    }

    double proximity = GroundEffectMath.proximity(distToSurface, effectHeight);
    double surfaceY = hitLoc.getY();

    // Apply the ground effect here rather than letting the client do it. Moving a player with
    // setVelocity fires PlayerVelocityEvent, which essentially every anticheat respects, so the
    // exemption problem largely inverts: the server is the one claiming the speed. It also means
    // a player with no mod at all gets the effect, which is the whole point.
    if (serverAuthoritative && hSpeed >= effectSpeedThreshold * maxSpeed) {
      applyGroundEffect(player, vel, hSpeed, proximity);
    }

    // Normalised travel + right vectors
    double tx = vel.getX() / hSpeed;
    double tz = vel.getZ() / hSpeed;
    double rx = tz;
    double rz = -tx;

    int playerTick = player.getTicksLived();
    Block hitBlock = cached.result().getHitBlock();
    BlockData hitData = hitBlock.getBlockData();
    boolean isWater =
        hitBlock.getType() == Material.WATER
            || hitBlock.getType() == Material.BUBBLE_COLUMN
            || hitBlock.getType() == Material.KELP
            || hitBlock.getType() == Material.KELP_PLANT
            || hitBlock.getType() == Material.SEAGRASS
            || hitBlock.getType() == Material.TALL_SEAGRASS
            || (hitData instanceof Waterlogged wl && wl.isWaterlogged());

    boolean aboveThreshold = hSpeed >= effectSpeedThreshold * maxSpeed;
    if (aboveThreshold) {
      feedbackActive.add(id);
      feedback.effectActive(player, proximity, tick);
    } else {
      endFeedback(id);
    }

    if (!particlesEnabled) return;
    List<Player> viewers = viewersWithoutMod(pos);
    if (viewers.isEmpty()) return;

    // Vortex + contact burst: every 2 ticks
    if (playerTick % 2 == 0) {
      if (aboveThreshold) {
        double wingOffset = 1.2;
        double vortexOut = 0.12 * proximity;
        spawn(
            viewers,
            Particle.CLOUD,
            pos.getX() + rx * wingOffset,
            pos.getY() + 0.3,
            pos.getZ() + rz * wingOffset,
            0,
            rx * vortexOut - tx * 0.03,
            0.01,
            rz * vortexOut - tz * 0.03,
            0.0);
        spawn(
            viewers,
            Particle.CLOUD,
            pos.getX() - rx * wingOffset,
            pos.getY() + 0.3,
            pos.getZ() - rz * wingOffset,
            0,
            -rx * vortexOut - tx * 0.03,
            0.01,
            -rz * vortexOut - tz * 0.03,
            0.0);
      }

      if (isWater && distToSurface <= waterSprayHeight) {
        double waterProx = 1.0 - (distToSurface / waterSprayHeight);
        int contactCount = 2 + (int) (waterProx * 3);
        spawn(
            viewers,
            Particle.SPLASH,
            pos.getX() + rx,
            surfaceY + 0.05,
            pos.getZ() + rz,
            contactCount,
            0.2,
            0.05,
            0.2,
            1.0);
        spawn(
            viewers,
            Particle.SPLASH,
            pos.getX() - rx,
            surfaceY + 0.05,
            pos.getZ() - rz,
            contactCount,
            0.2,
            0.05,
            0.2,
            1.0);
      }
    }

    // Heavy loops: every 3 ticks
    if (playerTick % 3 != 0) return;

    if (isWater && distToSurface <= waterSprayHeight) {
      double waterProx = 1.0 - (distToSurface / waterSprayHeight);

      // Wingtip spray arcs
      int sprayCount = 2 + (int) (waterProx * hSpeed * 6);
      for (int i = 0; i < Math.min(sprayCount, 8); i++) {
        double wingPos = 0.8 + random.nextDouble() * 0.7;
        double jitter = (random.nextDouble() - 0.5) * 0.3;
        double outward = (0.3 + random.nextDouble() * 0.3) * waterProx;
        double forward = hSpeed * (0.08 + random.nextDouble() * 0.08);
        double up = (0.9 + random.nextDouble() * 1.2) * waterProx;
        spawn(
            viewers,
            Particle.SPLASH,
            pos.getX() + rx * wingPos + tx * jitter,
            surfaceY + 0.05,
            pos.getZ() + rz * wingPos + tz * jitter,
            0,
            rx * outward + tx * forward,
            up,
            rz * outward + tz * forward,
            1.0);
        spawn(
            viewers,
            Particle.SPLASH,
            pos.getX() - rx * wingPos + tx * jitter,
            surfaceY + 0.05,
            pos.getZ() - rz * wingPos + tz * jitter,
            0,
            -rx * outward + tx * forward,
            up,
            -rz * outward + tz * forward,
            1.0);
      }

      // Wake trail
      int wakeCount = 1 + (int) (waterProx * hSpeed * 3);
      for (int i = 0; i < Math.min(wakeCount, 5); i++) {
        double back = 0.3 + random.nextDouble() * 2.0;
        double side = (random.nextDouble() - 0.5) * 0.8;
        spawn(
            viewers,
            Particle.SPLASH,
            pos.getX() - tx * back + rx * side,
            surfaceY + 0.05,
            pos.getZ() - tz * back + rz * side,
            0,
            (random.nextDouble() - 0.5) * 0.04,
            0.08 + random.nextDouble() * 0.08,
            (random.nextDouble() - 0.5) * 0.04,
            1.0);
      }

      // Fine mist
      if (waterProx > 0.5 && random.nextInt(3) == 0) {
        spawn(
            viewers,
            Particle.FALLING_WATER,
            pos.getX()
                + tx * random.nextDouble() * 1.5
                + rx * (random.nextDouble() - 0.5) * 1.5,
            surfaceY + 0.15 + random.nextDouble() * 0.4,
            pos.getZ()
                + tz * random.nextDouble() * 1.5
                + rz * (random.nextDouble() - 0.5) * 1.5,
            0,
            tx * 0.02,
            0.02,
            tz * 0.02,
            1.0);
      }

    } else if (!isWater) {
      // Block-accurate surface dust
      int dustCount = 1 + (int) (proximity * hSpeed * 1.5);
      for (int i = 0; i < Math.min(dustCount, 4); i++) {
        double sx = (random.nextDouble() - 0.5) * 2.5;
        double sz = (random.nextDouble() - 0.5) * 2.5;
        spawn(
            viewers,
            Particle.BLOCK,
            pos.getX() + sx,
            surfaceY + 0.1,
            pos.getZ() + sz,
            0,
            sx * 0.04,
            0.05 + random.nextDouble() * 0.08,
            sz * 0.04,
            0.0,
            hitData);
      }

      // POOF puffs
      if (proximity > 0.3) {
        int puffCount = 1 + (int) (proximity * hSpeed * 0.5);
        for (int i = 0; i < Math.min(puffCount, 2); i++) {
          double back = 0.5 + random.nextDouble() * 1.5;
          double side = (random.nextDouble() - 0.5);
          spawn(
              viewers,
              Particle.POOF,
              pos.getX() - tx * back + rx * side,
              surfaceY + 0.2 + random.nextDouble() * 0.3,
              pos.getZ() - tz * back + rz * side,
              0,
              (random.nextDouble() - 0.5) * 0.02,
              0.03 + random.nextDouble() * 0.03,
              (random.nextDouble() - 0.5) * 0.02,
              1.0);
        }
      }
    }
  }

  /** Players near enough to see this who need it sent. The mod draws its own, on every client. */
  private List<Player> viewersWithoutMod(Location pos) {
    List<Player> viewers = new ArrayList<>();
    for (Player viewer : pos.getNearbyPlayers(PARTICLE_RANGE)) {
      if (!plugin.drawsOwnParticles(viewer)) viewers.add(viewer);
    }
    return viewers;
  }

  private static void spawn(
      List<Player> viewers,
      Particle particle,
      double x,
      double y,
      double z,
      int count,
      double offsetX,
      double offsetY,
      double offsetZ,
      double extra) {
    spawn(viewers, particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, null);
  }

  private static void spawn(
      List<Player> viewers,
      Particle particle,
      double x,
      double y,
      double z,
      int count,
      double offsetX,
      double offsetY,
      double offsetZ,
      double extra,
      BlockData data) {
    for (Player viewer : viewers) {
      viewer.spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, data);
    }
  }

  public void cleanup() {
    hitCache.clear();
    glidingPlayers.clear();
    feedbackActive.clear();
  }

  /**
   * The server half of the ground effect: the same two forces the Fabric client applies, from the
   * same curves.
   *
   * <p>A modded client is sent zeroed acceleration and lift precisely so this cannot double up
   * with the client's own. See {@code SlipstreamPlugin.sendConfig}.
   */
  private void applyGroundEffect(Player player, Vector vel, double hSpeed, double proximity) {
    if (!player.hasPermission("slipstream.use")) return;
    double ySpeed = vel.getY();
    double boost = GroundEffectMath.boostDelta(hSpeed, ySpeed, proximity, acceleration, maxSpeed);
    double lift =
        GroundEffectMath.liftForce(
            ySpeed, -player.getLocation().getPitch(), proximity, liftStrength, hSpeed, maxSpeed);
    if (boost == 0.0 && lift == 0.0) return;

    Vector next = vel.clone();
    if (boost != 0.0) {
      next.setX(vel.getX() + (vel.getX() / hSpeed) * boost);
      next.setZ(vel.getZ() + (vel.getZ() / hSpeed) * boost);
      // The curve refuses to accelerate at or above the ceiling, but the composed vector can
      // still land past it, so clamp rather than trust the inputs.
      double nextH = Math.sqrt(next.getX() * next.getX() + next.getZ() * next.getZ());
      if (nextH > maxSpeed && nextH > 1.0e-6) {
        next.setX(next.getX() * (maxSpeed / nextH));
        next.setZ(next.getZ() * (maxSpeed / nextH));
      }
    }
    if (lift != 0.0) next.setY(ySpeed + lift);
    player.setVelocity(next);
  }

  private record CachedHit(RayTraceResult result, Vector pos, long tick) {}
}
