package de.kimmlingen.dddlens.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Removes folders of tests that Windows does not let go at once: Git writes its objects read-only, and a child process
 * that was just stopped may still hold a file for a moment. Use it for folders with Git repositories or child
 * processes, e.g. with {@code @TempDir(cleanup = CleanupMode.NEVER)} and a call in {@code @AfterEach}.
 */
public final class TestFolders {

    /** How often a removal is tried. */
    static final int ATTEMPTS = 25;

    /** Pause between two attempts. */
    static final Duration PAUSE = Duration.ofMillis(200);

    private TestFolders() {
    }

    /**
     * Makes every file and folder below a folder writable.
     *
     * @param folder the folder; nothing happens if it does not exist
     */
    public static void makeWritable(final Path folder) {
        if (!Files.exists(folder)) {
            return;
        }
        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<>() {

                @Override
                public FileVisitResult preVisitDirectory(final Path dir, final BasicFileAttributes attrs) {
                    dir.toFile().setWritable(true);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs) {
                    file.toFile().setWritable(true);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path file, final IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Removes a folder with everything in it: makes it writable and tries again for a limited time while files are
     * still held. What is left after the last attempt is reported on standard error and does not fail the test.
     *
     * @param folder the folder; nothing happens if it does not exist
     * @return {@code true} if the folder is gone
     */
    public static boolean deleteQuietly(final Path folder) {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            makeWritable(folder);
            final List<Path> left = deleteOnce(folder);
            if (left.isEmpty()) {
                return true;
            }
            if (attempt == ATTEMPTS) {
                System.err.println("Could not remove " + left.size() + " entries below " + folder + ", e.g. "
                    + left.getFirst());
                return false;
            }
            pause();
        }
        return false;
    }

    private static List<Path> deleteOnce(final Path folder) {
        if (!Files.exists(folder)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.sorted(Comparator.reverseOrder()).filter(path -> !delete(path)).toList();
        } catch (final IOException | UncheckedIOException e) {
            return List.of(folder);
        }
    }

    private static boolean delete(final Path path) {
        try {
            Files.deleteIfExists(path);
            return true;
        } catch (final IOException e) {
            return false;
        }
    }

    private static void pause() {
        try {
            Thread.sleep(PAUSE);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
