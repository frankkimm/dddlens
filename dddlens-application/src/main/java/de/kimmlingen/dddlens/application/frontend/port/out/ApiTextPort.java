package de.kimmlingen.dddlens.application.frontend.port.out;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Reads the text of a description of interfaces: from a file, from {@code META-INF/openapi.yaml} of an archive, or
 * from an address.
 */
public interface ApiTextPort {

    /**
     * Reads a file.
     *
     * @param file the file
     * @return its text; empty if it does not exist or cannot be read
     */
    Optional<String> file(Path file);

    /**
     * Reads the description inside an archive.
     *
     * @param archive a jar
     * @return the text of {@code META-INF/openapi.yaml} (or {@code .json}); empty if there is none
     */
    Optional<String> archive(Path archive);

    /**
     * Fetches a description.
     *
     * @param address the address
     * @return its text; empty if it cannot be fetched
     */
    Optional<String> address(String address);

    /**
     * Tells the descriptions inside an archive: {@code META-INF/openapi.yaml} and {@code META-INF/asyncapi.yaml}
     * (each also {@code .yml} or {@code .json}).
     *
     * @param archive a jar
     * @return the absolute locations of the descriptions, e.g. {@code jar:file:/…/a.jar!/META-INF/asyncapi.yaml};
     *         empty if there is none
     */
    default List<String> descriptions(final Path archive) {
        return List.of();
    }

    /**
     * Reads a document at an absolute location, e.g. one a description refers to.
     *
     * @param location a file ({@code file:}), an entry of a jar ({@code jar:file:…!/entry}) or an address
     * @return its text; empty if it cannot be read
     */
    default Optional<String> location(final String location) {
        return Optional.empty();
    }

    /**
     * Finds the AsyncAPI descriptions in the files of a project: YAML and JSON files whose first key is
     * {@code asyncapi}, outside of build output, dependencies and version control.
     *
     * @param directory the folder of the project
     * @return the files, sorted; empty if there is none or the folder cannot be read
     */
    default List<Path> asyncApiFiles(final Path directory) {
        return List.of();
    }
}
