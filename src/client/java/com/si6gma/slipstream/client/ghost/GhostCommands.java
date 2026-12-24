package com.si6gma.slipstream.client.ghost;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.si6gma.slipstream.Slipstream;
import com.si6gma.slipstream.ghost.Flight;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** {@code /slipstream ghost}: race your last glide, or save one to race later. */
public final class GhostCommands {

  private GhostCommands() {}

  public static LiteralArgumentBuilder<FabricClientCommandSource> build() {
    return ClientCommands.literal("ghost")
        .then(
            ClientCommands.literal("race")
                .executes(context -> race(context.getSource(), GhostRace.lastFlight()))
                .then(
                    ClientCommands.argument("name", StringArgumentType.word())
                        .suggests(
                            (context, suggestions) -> {
                              String typed = suggestions.getRemainingLowerCase();
                              for (String name : names(context.getSource())) {
                                if (name.toLowerCase(Locale.ROOT).startsWith(typed)) {
                                  suggestions.suggest(name);
                                }
                              }
                              return suggestions.buildFuture();
                            })
                        .executes(GhostCommands::raceSaved)))
        .then(
            ClientCommands.literal("save")
                .then(
                    ClientCommands.argument("name", StringArgumentType.word())
                        .executes(GhostCommands::save)))
        .then(ClientCommands.literal("list").executes(GhostCommands::list))
        .then(
            ClientCommands.literal("stop")
                .executes(
                    context ->
                        reply(
                            context.getSource(),
                            GhostRace.stop() ? "slipstream.ghost.stopped" : "slipstream.ghost.none")));
  }

  private static int race(FabricClientCommandSource source, Flight flight) {
    if (!GhostRace.isAvailable(source.getClient())) return fail(source, "singleplayer_only");
    if (flight == null) return fail(source, "no_flight");
    String here = source.getPlayer().level().dimension().identifier().toString();
    if (!flight.dimension().equals(here)) return fail(source, "wrong_dimension", flight.dimension());
    GhostRace.arm(source.getPlayer(), flight);
    var start = flight.start().position();
    return reply(
        source,
        "slipstream.ghost.armed",
        seconds(flight),
        Math.round(start.x),
        Math.round(start.y),
        Math.round(start.z));
  }

  private static int raceSaved(CommandContext<FabricClientCommandSource> context) {
    FabricClientCommandSource source = context.getSource();
    if (!GhostRace.isAvailable(source.getClient())) return fail(source, "singleplayer_only");
    String name = StringArgumentType.getString(context, "name");
    FlightLibrary library = library(source);
    if (!FlightLibrary.isValidName(name) || !library.has(name)) {
      return fail(source, "unknown", name);
    }
    try {
      return race(source, library.load(name));
    } catch (IOException e) {
      Slipstream.LOGGER.warn("Could not read flight {}", name, e);
      return fail(source, "unreadable", name);
    }
  }

  private static int save(CommandContext<FabricClientCommandSource> context) {
    FabricClientCommandSource source = context.getSource();
    if (!GhostRace.isAvailable(source.getClient())) return fail(source, "singleplayer_only");
    Flight flight = GhostRace.lastFlight();
    if (flight == null) return fail(source, "no_flight");
    String name = StringArgumentType.getString(context, "name");
    if (!FlightLibrary.isValidName(name)) return fail(source, "bad_name");
    FlightLibrary library = library(source);
    if (library.has(name)) return fail(source, "taken", name);
    try {
      library.save(name, flight);
    } catch (IOException e) {
      Slipstream.LOGGER.warn("Could not save flight {}", name, e);
      return fail(source, "unwritable", name);
    }
    return reply(source, "slipstream.ghost.saved", name, seconds(flight));
  }

  private static int list(CommandContext<FabricClientCommandSource> context) {
    FabricClientCommandSource source = context.getSource();
    if (!GhostRace.isAvailable(source.getClient())) return fail(source, "singleplayer_only");
    List<String> names = names(source);
    if (names.isEmpty()) return reply(source, "slipstream.ghost.list_empty");
    return reply(source, "slipstream.ghost.list", String.join(", ", names));
  }

  private static List<String> names(FabricClientCommandSource source) {
    if (!GhostRace.isAvailable(source.getClient())) return List.of();
    try {
      return library(source).names();
    } catch (IOException e) {
      Slipstream.LOGGER.warn("Could not list flights", e);
      return List.of();
    }
  }

  private static FlightLibrary library(FabricClientCommandSource source) {
    return new FlightLibrary(source.getClient().getSingleplayerServer());
  }

  private static String seconds(Flight flight) {
    return String.format(Locale.ROOT, "%.1f", flight.seconds());
  }

  private static int reply(FabricClientCommandSource source, String key, Object... args) {
    source.sendFeedback(Component.translatable(key, args));
    return 1;
  }

  private static int fail(FabricClientCommandSource source, String key, Object... args) {
    source.sendError(Component.translatable("slipstream.ghost.error." + key, args));
    return 0;
  }
}
