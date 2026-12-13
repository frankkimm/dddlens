package de.kimmlingen.dddlens.adapter.out.process;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Removes what earlier processes of dddlens left in the folder for temporary files when they ended abruptly: copies of
 * compiled sources, jobs and logs of the renderers and rendered charts. Each run removes its own; this catches the
 * rest, so that a container with that folder on a volume does not fill it.
 */
final class TemporaryLeftovers {

    /** Prefix of the temporary files and folders of dddlens (sources, renderers, charts, history, wizard). */
    static final String PREFIX = "dddlens-";

    /** Age from which a leftover in a shared folder for temporary files belongs to no running process any more. */
    static final Duration AGE = Duration.ofHours(12);

    private TemporaryLeftovers() {
    }

    /**
     * Removes the leftovers older than the given age.
     *
     * @param folder the folder for temporary files
     * @param now    the time now
     * @param age    the age from which an entry is a leftover: {@link #AGE} in a shared folder, zero below the central
     *               folder, which only one process of dddlens uses, as in a container
     * @return the number of entries removed
     */
    static int clean(final Path folder, final Instant now, final Duration age) {
        if (!Files.isDirectory(folder)) {
            return 0;
        }
        int removed = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder, entry -> leftover(entry, now, age))) {
            for (final Path entry : entries) {
                if (delete(entry)) {
                    removed++;
                }
            }
        } catch (final IOException | RuntimeException e) {
            // what cannot be listed stays; the next start tries again
        }
        return removed;
    }

    private static boolean leftover(final Path entry, final Instant now, final Duration age) {
        final String name = entry.getFileName().toString();
        if (!name.startsWith(PREFIX)) {
            return false;
        }
        try {
            return Files.getLastModifiedTime(entry).toInstant().isBefore(now.minus(age));
        } catch (final IOException e) {
            return false;
        }
    }

    private static boolean delete(final Path entry) {
        try (Stream<Path> files = Files.walk(entry)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
            return true;
        } catch (final IOException | UncheckedIOException e) {
            return false;
        }
    }
}
