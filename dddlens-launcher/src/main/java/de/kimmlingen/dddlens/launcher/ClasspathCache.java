package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The remembered class path of a mode, so that later starts need neither the network nor the resolver: one file per
 * version and mode below the central folder, {@code launcher/<version>/<mode>.classpath}. Its first line names the
 * repositories it was resolved from; a list from other repositories counts as missing. Then one absolute jar file
 * per line; the jars themselves stay in the local Maven repository. Written through a temporary file in the same
 * folder and an atomic move, so that an interrupted start never leaves half a list.
 */
public final class ClasspathCache {

    private static final String HEADER = "# dddlens class path, resolved from: ";

    private final Path folder;

    /**
     * Creates the cache of a version.
     *
     * @param home    the central folder of dddlens
     * @param version the version of dddlens
     */
    public ClasspathCache(final Path home, final String version) {
        this.folder = home.resolve("launcher").resolve(version);
    }

    /**
     * The file of a mode.
     *
     * @param mode the mode
     * @return {@code launcher/<version>/<mode>.classpath} below the central folder
     */
    public Path file(final Mode mode) {
        return folder.resolve(mode.key() + ".classpath");
    }

    /**
     * The remembered class path of a mode.
     *
     * @param mode   the mode
     * @param origin the repositories of this start, as {@link Resolution#origin()} names them
     * @return the jars; empty if there is no list, it cannot be read or it was resolved from other repositories
     */
    public Optional<List<Path>> read(final Mode mode, final String origin) {
        final Path file = file(mode);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            final List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.getFirst().equals(HEADER + origin)) {
                return Optional.empty();
            }
            final List<Path> jars = new ArrayList<>();
            for (final String line : lines.subList(1, lines.size())) {
                if (!line.isBlank()) {
                    jars.add(Path.of(line.strip()));
                }
            }
            return jars.isEmpty() ? Optional.empty() : Optional.of(List.copyOf(jars));
        } catch (final IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * Remembers the class path of a mode.
     *
     * @param mode   the mode
     * @param origin the repositories it was resolved from
     * @param jars   the jars
     * @throws IOException if the file cannot be written
     */
    public void write(final Mode mode, final String origin, final List<Path> jars) throws IOException {
        Files.createDirectories(folder);
        final List<String> lines = new ArrayList<>();
        lines.add(HEADER + origin);
        jars.forEach(jar -> lines.add(jar.toAbsolutePath().toString()));
        final Path temporary = Files.createTempFile(folder, mode.key(), ".tmp");
        try {
            Files.write(temporary, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file(mode), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            } catch (final AtomicMoveNotSupportedException e) {
                Files.move(temporary, file(mode), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * The jars of a class path that are not there.
     *
     * @param jars the class path
     * @return the missing ones, in their order
     */
    public static List<Path> missing(final List<Path> jars) {
        return jars.stream().filter(jar -> !Files.isRegularFile(jar)).toList();
    }
}
