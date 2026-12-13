package de.kimmlingen.dddlens.adapter.out.bpmn;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Finds the files of process models: in folders at any depth, in archives among their entries, or a single file.
 * Files end with {@code .bpmn} or {@code .bpmn20.xml}. Folders of tools and builds of other kinds are skipped.
 */
final class ProcessFileFinder {

    private static final Set<String> SKIPPED = Set.of(".git", ".idea", ".vscode", "node_modules", ".dddlens");

    private ProcessFileFinder() {
    }

    /**
     * A file found.
     *
     * @param path    path inside the place it was found, with {@code /}
     * @param content its bytes, or {@code null} if it could not be read
     * @param problem why it could not be read, or {@code null}
     * @param file    the file in a folder, absolute; {@code null} inside an archive
     */
    record Found(String path, byte[] content, String problem, Path file) {

        /**
         * Creates a find inside an archive.
         *
         * @param path    path
         * @param content bytes or {@code null}
         * @param problem problem or {@code null}
         */
        Found(final String path, final byte[] content, final String problem) {
            this(path, content, problem, null);
        }
    }

    /**
     * Tells whether a name is one of a process model.
     *
     * @param name file name or path
     * @return {@code true} for {@code .bpmn} and {@code .bpmn20.xml}
     */
    static boolean isModel(final String name) {
        final String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".bpmn") || lower.endsWith(".bpmn20.xml");
    }

    /**
     * Finds the files of a place.
     *
     * @param place folder, archive or file
     * @return the files, sorted by path
     */
    static List<Found> find(final Path place) {
        final List<Found> result = new ArrayList<>();
        if (Files.isDirectory(place)) {
            try (Stream<Path> files = Files.walk(place)) {
                files.filter(Files::isRegularFile).filter(file -> isModel(file.getFileName().toString()))
                    .filter(file -> !skipped(place.relativize(file)))
                    .forEach(file -> result.add(read(place.relativize(file).toString().replace('\\', '/'), file)));
            } catch (final IOException | UncheckedIOException e) {
                result.add(new Found(place.getFileName() + "/", null, e.getMessage()));
            }
        } else if (Files.isRegularFile(place) && isModel(place.getFileName().toString())) {
            result.add(read(place.getFileName().toString(), place));
        } else if (Files.isRegularFile(place)) {
            archive(place, result);
        }
        result.sort(java.util.Comparator.comparing(Found::path));
        return result;
    }

    private static boolean skipped(final Path relative) {
        for (final Path segment : relative) {
            if (SKIPPED.contains(segment.toString())) {
                return true;
            }
        }
        return false;
    }

    private static Found read(final String path, final Path file) {
        try {
            if (Files.size(file) > BpmnModelReader.MAX_SIZE) {
                return new Found(path, null, "larger than " + BpmnModelReader.MAX_SIZE / (1024 * 1024) + " MB");
            }
            return new Found(path, Files.readAllBytes(file), null, file.toAbsolutePath().normalize());
        } catch (final IOException e) {
            return new Found(path, null, e.getMessage());
        }
    }

    private static void archive(final Path file, final List<Found> result) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            final Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                final ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || !isModel(entry.getName())) {
                    continue;
                }
                if (entry.getSize() > BpmnModelReader.MAX_SIZE) {
                    result.add(new Found(entry.getName(), null, "larger than "
                        + BpmnModelReader.MAX_SIZE / (1024 * 1024) + " MB"));
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    result.add(new Found(entry.getName(), in.readNBytes(BpmnModelReader.MAX_SIZE + 1), null));
                }
            }
        } catch (final IOException e) {
            // not an archive, or one that cannot be opened: it holds no models dddlens can read
        }
    }
}
