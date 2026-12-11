package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Reads and writes single text files in UTF-8 with line feeds as written.
 */
public class TextFileAdapter implements TextFilePort {

    /**
     * Creates the adapter.
     */
    public TextFileAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> read(final Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Cannot read " + file + ": " + e.getMessage(),
                e);
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Instant> modified(final Path file) {
        try {
            return Files.isRegularFile(file) ? Optional.of(Files.getLastModifiedTime(file).toInstant())
                : Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public long size(final Path file) {
        try {
            return Files.isRegularFile(file) ? Files.size(file) : -1;
        } catch (final IOException e) {
            return -1;
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> files(final Path directory, final String ending) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(Files::isRegularFile)
                .filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ending))
                .sorted().toList();
        } catch (final IOException e) {
            return List.of();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> write(final Path directory, final List<Document> documents) {
        final List<Path> written = new ArrayList<>();
        for (final Document document : documents) {
            final Path file = directory.resolve(document.fileName());
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, document.content(), StandardCharsets.UTF_8);
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + file + ": "
                    + e.getMessage(), e);
            }
            written.add(file);
        }
        return written;
    }
}
