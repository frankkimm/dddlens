package de.kimmlingen.dddlens.adapter.out.deployment;

import de.kimmlingen.dddlens.spi.deployment.DeploymentFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * The neutral fixtures of deliveries shared with the acceptance tests.
 */
public final class Fixtures {

    /** Folder of the fixtures. */
    public static final Path ROOT = Path.of("../dddlens-acceptance-tests/src/test/resources/deployment");

    private Fixtures() {
    }

    /**
     * Reads the YAML files below a folder of a branch of a fixture repository.
     *
     * @param repository name of the repository
     * @param branch     the branch
     * @param folder     folder inside, empty for all
     * @return the files with paths relative to the branch
     */
    public static DeploymentFiles files(final String repository, final String branch, final String folder) {
        final Path base = ROOT.resolve("repositories").resolve(repository).resolve(branch);
        try (Stream<Path> walk = Files.walk(folder.isEmpty() ? base : base.resolve(folder))) {
            return new DeploymentFiles("https://git.example.com/shop/" + repository + ".git", branch, walk
                .filter(Files::isRegularFile).filter(file -> file.toString().endsWith(".yaml")).sorted()
                .map(file -> new DeploymentFiles.File(base.relativize(file).toString().replace('\\', '/'),
                    read(file))).toList());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Reads a file of the fixtures.
     *
     * @param path path below the folder of the fixtures
     * @return the text
     */
    public static String text(final String path) {
        return read(ROOT.resolve(path));
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
