package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes single text files in UTF-8, for inputs and outputs that are not part of a documentation run.
 */
public interface TextFilePort {

    /**
     * Reads a file.
     *
     * @param file the file
     * @return the content; empty if the file does not exist or is a directory
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the file exists but cannot be read
     */
    Optional<String> read(Path file);

    /**
     * Tells when a file was last changed.
     *
     * @param file the file
     * @return the time; empty if the file does not exist or the time is unknown
     */
    default Optional<Instant> modified(final Path file) {
        return Optional.empty();
    }

    /**
     * Tells the size of a file.
     *
     * @param file the file
     * @return the size in bytes; {@code -1} if the file does not exist or the size is unknown
     */
    default long size(final Path file) {
        return -1;
    }

    /**
     * Lists the files of a directory with an ending, without its sub folders.
     *
     * @param directory the directory
     * @param ending    ending of the file names, e.g. {@code .json}
     * @return the files sorted by name; empty if the directory does not exist
     */
    default List<Path> files(final Path directory, final String ending) {
        return List.of();
    }

    /**
     * Writes documents into a directory, creating it if necessary; existing files are replaced.
     *
     * @param directory the directory
     * @param documents the documents, each under its file name
     * @return the written files in the order of the documents
     * @throws DddlensException with {@link DddlensException#OUTPUT_FAILED} if a file cannot be written
     */
    List<Path> write(Path directory, List<Document> documents);
}
