package com.si6gma.slipstream.client.ghost;

import com.si6gma.slipstream.ghost.Flight;
import com.si6gma.slipstream.ghost.FlightCodec;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

/** Saved flights. They live inside the world they were flown in, so they move and back up with it. */
final class FlightLibrary {

  private static final String EXTENSION = ".flight";

  /** Names become file names, so nothing that could step outside the folder. */
  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

  private final Path folder;

  FlightLibrary(IntegratedServer server) {
    this.folder = server.getWorldPath(LevelResource.ROOT).resolve("slipstream").resolve("flights");
  }

  static boolean isValidName(String name) {
    return NAME.matcher(name).matches();
  }

  void save(String name, Flight flight) throws IOException {
    Files.createDirectories(folder);
    try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(file(name)))) {
      FlightCodec.write(flight, out);
    }
  }

  Flight load(String name) throws IOException {
    try (InputStream in = new BufferedInputStream(Files.newInputStream(file(name)))) {
      return FlightCodec.read(in);
    }
  }

  boolean has(String name) {
    return Files.isRegularFile(file(name));
  }

  List<String> names() throws IOException {
    if (!Files.isDirectory(folder)) return List.of();
    try (Stream<Path> files = Files.list(folder)) {
      return files
          .map(path -> path.getFileName().toString())
          .filter(name -> name.endsWith(EXTENSION))
          .map(name -> name.substring(0, name.length() - EXTENSION.length()))
          .sorted()
          .toList();
    }
  }

  private Path file(String name) {
    return folder.resolve(name + EXTENSION);
  }
}
