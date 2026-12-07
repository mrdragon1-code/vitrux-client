package dev.vitrux.client.utils.files;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.utils.Utils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Builds up to 1.0.1 called every singleplayer world "minecraft", so all of them shared one waypoint file and one stash
 * folder, also inside profiles. On the first start of a newer build each world that already exists gets its own copy. The
 * shared originals are left where they are, and worlds created afterwards start empty.
 */
public final class SharedWorldData {
    private static final String SHARED = "minecraft";
    private static final String DONE_MARKER = "world-data-copied";
    private static final List<String> STASH_FILES = List.of("stashes.json", "stashes.csv");

    private SharedWorldData() {
    }

    public static void copyToWorlds(Path clientFolder, Path saves) {
        Path marker = clientFolder.resolve(DONE_MARKER);
        if (Files.exists(marker)) return;

        try {
            List<Path> waypointFolders = new ArrayList<>(subfolders(clientFolder.resolve("profiles")));
            waypointFolders.add(clientFolder.resolve("waypoints"));
            Path stashes = clientFolder.resolve("stashes");

            for (Path world : subfolders(saves)) {
                String name = Utils.toFileName(world.getFileName().toString());
                for (Path folder : waypointFolders) {
                    copyIfAbsent(folder.resolve(SHARED + ".nbt"), folder.resolve(name + ".nbt"));
                }
                for (String file : STASH_FILES) {
                    copyIfAbsent(stashes.resolve(SHARED).resolve(file), stashes.resolve(name).resolve(file));
                }
            }

            Files.createDirectories(clientFolder);
            Files.createFile(marker);
        } catch (IOException | UncheckedIOException e) {
            VitruxClient.LOG.error("Could not copy the shared waypoints and stashes to each world, trying again at the next start", e);
        }
    }

    private static List<Path> subfolders(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();

        try (Stream<Path> entries = Files.list(folder)) {
            return entries.filter(Files::isDirectory).toList();
        }
    }

    private static void copyIfAbsent(Path source, Path target) throws IOException {
        if (!Files.isRegularFile(source) || Files.exists(target)) return;

        Files.createDirectories(target.getParent());
        Files.copy(source, target);
    }
}
