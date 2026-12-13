package de.kimmlingen.dddlens.adapter.out.render.cache;

import de.kimmlingen.dddlens.application.diagrams.port.out.ImageCachePort;
import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Keeps rendered images as files {@code <key>.svg} in a folder, by default {@code cache/bpmn} of the central folder.
 * The folder stays below a size limit: after writing, the files used longest ago are removed first. Reading an image
 * marks it as used. Failures to read or write are no errors; the image is then rendered.
 */
public class FileImageCacheAdapter implements ImageCachePort {

    /** Default limit of the folder: 200 MB. */
    public static final long DEFAULT_LIMIT = 200L * 1024 * 1024;

    private static final Pattern KEY = Pattern.compile("[0-9a-f]{64}");

    private final Path folder;
    private final long limit;

    /**
     * Creates the cache in {@code cache/bpmn} of the central folder (default {@code ~/.dddlens}) with the default limit.
     */
    public FileImageCacheAdapter() {
        this(DddlensHome.current().cache("bpmn"), DEFAULT_LIMIT);
    }

    /**
     * Creates the cache.
     *
     * @param folder the folder
     * @param limit  the most bytes the folder may hold
     */
    public FileImageCacheAdapter(final Path folder, final long limit) {
        this.folder = Objects.requireNonNull(folder, "folder");
        this.limit = limit;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> read(final String key) {
        if (!KEY.matcher(key).matches()) {
            return Optional.empty();
        }
        final Path file = folder.resolve(key + ".svg");
        try {
            if (!Files.isRegularFile(file)) {
                return Optional.empty();
            }
            final String svg = Files.readString(file, StandardCharsets.UTF_8);
            Files.setLastModifiedTime(file, FileTime.from(Instant.now()));
            return Optional.of(svg);
        } catch (final IOException | UncheckedIOException e) {
            return Optional.empty();
        }
    }

    /**
     * {@inheritDoc}. The file is written next to its place and then moved, so that no half file is ever read.
     */
    @Override
    public void write(final String key, final String svg) {
        if (!KEY.matcher(key).matches()) {
            return;
        }
        try {
            Files.createDirectories(folder);
            final Path part = Files.createTempFile(folder, key, ".part");
            Files.writeString(part, svg, StandardCharsets.UTF_8);
            Files.move(part, folder.resolve(key + ".svg"), StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
            trim();
        } catch (final IOException | UncheckedIOException e) {
            // the image is rendered again next time
        }
    }

    /** Removes the files used longest ago until the folder is below the limit. */
    private void trim() throws IOException {
        final List<Path> files = new ArrayList<>();
        try (Stream<Path> listed = Files.list(folder)) {
            listed.filter(file -> file.getFileName().toString().endsWith(".svg")).forEach(files::add);
        }
        long size = 0;
        for (final Path file : files) {
            size += Files.size(file);
        }
        if (size <= limit) {
            return;
        }
        files.sort(Comparator.comparing(FileImageCacheAdapter::modified));
        for (final Path file : files) {
            if (size <= limit) {
                break;
            }
            final long length = Files.size(file);
            Files.deleteIfExists(file);
            size -= length;
        }
    }

    private static FileTime modified(final Path file) {
        try {
            return Files.getLastModifiedTime(file);
        } catch (final IOException e) {
            return FileTime.fromMillis(0);
        }
    }
}
