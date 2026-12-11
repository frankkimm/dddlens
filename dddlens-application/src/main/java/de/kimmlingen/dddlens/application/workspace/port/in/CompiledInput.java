package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Input of an analysis from compiled sources; closing it removes the temporary folder.
 *
 * @param input           the input with the basis {@code SOURCES}
 * @param temporaryFolder folder of the compiled sources
 */
public record CompiledInput(AnalysisInput input, Path temporaryFolder) implements AutoCloseable {

    /**
     * Checks the components.
     *
     * @param input           input; required
     * @param temporaryFolder folder; required
     */
    public CompiledInput {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(temporaryFolder, "temporaryFolder");
    }

    /**
     * Removes the temporary folder with its content as far as possible; read-only files are made writable first, and
     * a file that cannot be removed stays in the temporary folder of the system instead of failing the goal.
     */
    @Override
    public void close() {
        if (!Files.exists(temporaryFolder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(temporaryFolder)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> {
                try {
                    file.toFile().setWritable(true);
                    Files.delete(file);
                } catch (final IOException e) {
                    // left for the cleaning of the temporary folder of the system
                }
            });
        } catch (final IOException | UncheckedIOException e) {
            // left for the cleaning of the temporary folder of the system
        }
    }
}
