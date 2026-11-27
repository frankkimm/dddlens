package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.port.out.ProjectFolderPort;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Looks at folders on the file system; reads only.
 */
public class ProjectFolderAdapter implements ProjectFolderPort {

    /**
     * Creates the adapter.
     */
    public ProjectFolderAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Folder inspect(final Path directory) {
        if (!Files.isDirectory(directory)) {
            return new Folder(false, false, false, false, null);
        }
        final String config = CONFIG_FILES.stream().filter(file -> Files.isRegularFile(directory.resolve(file)))
            .findFirst().orElse(null);
        return new Folder(true, Files.isReadable(directory), Files.isWritable(directory),
            Files.isRegularFile(directory.resolve("pom.xml")), config);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean hasClasses(final Path directory) {
        if (!Files.isDirectory(directory)) {
            return false;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            return files.anyMatch(file -> file.getFileName().toString().endsWith(".class"));
        } catch (final IOException | UncheckedIOException e) {
            return false;
        }
    }
}
