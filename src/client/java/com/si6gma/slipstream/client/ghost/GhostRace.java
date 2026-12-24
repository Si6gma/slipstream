package com.si6gma.slipstream.client.ghost;

import com.si6gma.slipstream.ghost.Flight;
import com.si6gma.slipstream.ghost.FlightFrame;
import com.si6gma.slipstream.ghost.FlightRecorder;
import com.si6gma.slipstream.ghost.RaceClock;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Records every glide and replays one as a ghost to race.
 *
 * <p>Singleplayer only. A ghost leaves a wake that really pulls you along, and on a server that
 * would be a boost nobody else agreed to.
 */
public final class GhostRace {

  /** How near the ghost's start you must take off for the race to begin. */
  private static final double START_RADIUS = 32.0;

  private static final FlightRecorder RECORDER = new FlightRecorder();

  @Nullable private static Flight lastFlight;
  @Nullable private static Flight course;
  @Nullable private static GhostGlider ghost;

  /** Null while the ghost waits at the start. */
  @Nullable private static RaceClock clock;

  private static boolean wasGliding;

  /** The player the state above belongs to. A new one means a respawn or another world. */
  @Nullable private static LocalPlayer owner;

  private GhostRace() {}

  public static void register() {
    ClientTickEvents.START_CLIENT_TICK.register(GhostRace::moveGhost);
    ClientTickEvents.END_CLIENT_TICK.register(GhostRace::tick);
  }

  static boolean isAvailable(Minecraft client) {
    var server = client.getSingleplayerServer();
    return server != null && !server.isPublished();
  }

  @Nullable
  static Flight lastFlight() {
    return lastFlight;
  }

  /** Puts the ghost at the start of this flight, to leave when the player takes off nearby. */
  static void arm(LocalPlayer player, Flight flight) {
    stop();
    course = flight;
    ClientLevel level = (ClientLevel) player.level();
    ghost = new GhostGlider(level, player, flight.start());
    level.addEntity(ghost);
    // Already in the air: treat the next tick as the takeoff.
    wasGliding = false;
  }

  /** Ends any race. Returns whether there was one. */
  static boolean stop() {
    boolean racing = course != null;
    removeGhost();
    course = null;
    clock = null;
    return racing;
  }

  private static void removeGhost() {
    if (ghost != null && ghost.level() instanceof ClientLevel level) {
      level.removeEntity(GhostGlider.ENTITY_ID, Entity.RemovalReason.DISCARDED);
    }
    ghost = null;
  }

  /** Runs before entities tick, so the ghost is on this tick's frame by the end of it. */
  private static void moveGhost(Minecraft client) {
    if (client.isPaused() || ghost == null || course == null || clock == null) return;
    int next = clock.elapsed() + 1;
    if (next < course.frames().size()) {
      ghost.moveTo(course.frames().get(next));
    } else {
      removeGhost();
    }
  }

  private static void tick(Minecraft client) {
    LocalPlayer player = client.player;
    if (player != owner) {
      stop();
      RECORDER.reset();
      wasGliding = false;
      // Another world's flight is no use here, but dying mid run should not cost you the last one.
      if (player == null) lastFlight = null;
      owner = player;
    }
    if (player == null || client.isPaused()) return;
    if (!isAvailable(client)) {
      stop();
      return;
    }

    boolean gliding = player.isFallFlying();
    String dimension = player.level().dimension().identifier().toString();
    FlightFrame frame =
        gliding ? new FlightFrame(player.position(), player.getYRot(), player.getXRot()) : null;
    Flight finished = RECORDER.tick(frame, dimension);
    if (finished != null) lastFlight = finished;

    if (course != null) race(client, player, gliding);
    wasGliding = gliding;
  }

  private static void race(Minecraft client, LocalPlayer player, boolean gliding) {
    if (clock == null) {
      boolean tookOff = gliding && !wasGliding;
      double toStart = player.position().distanceTo(course.start().position());
      if (tookOff && toStart <= START_RADIUS) clock = new RaceClock(course);
      return;
    }

    clock.tick(player.position());
    if (clock.finished()) {
      say(client, result(clock.gapSeconds()));
      stop();
    } else if (!gliding) {
      say(
          client,
          Component.translatable(
              "slipstream.ghost.landed", Math.round(clock.completed() * 100.0)));
      stop();
    } else {
      client.gui.hud.setOverlayMessage(
          clock.onCourse()
              ? gap(clock.gapSeconds())
              : Component.translatable("slipstream.ghost.off_course"),
          false);
    }
  }

  private static MutableComponent gap(double seconds) {
    boolean leading = seconds < 0.0;
    return Component.translatable(
            leading ? "slipstream.ghost.leading" : "slipstream.ghost.trailing", format(seconds))
        .withStyle(leading ? ChatFormatting.GOLD : ChatFormatting.GRAY);
  }

  private static Component result(double seconds) {
    boolean won = seconds < 0.0;
    return Component.translatable(
            won ? "slipstream.ghost.won" : "slipstream.ghost.lost", format(seconds))
        .withStyle(won ? ChatFormatting.GOLD : ChatFormatting.GRAY);
  }

  private static String format(double seconds) {
    return String.format(Locale.ROOT, "%.2f", Math.abs(seconds));
  }

  private static void say(Minecraft client, Component message) {
    client.gui.hud.setOverlayMessage(message, false);
    client.player.sendSystemMessage(message);
  }
}
