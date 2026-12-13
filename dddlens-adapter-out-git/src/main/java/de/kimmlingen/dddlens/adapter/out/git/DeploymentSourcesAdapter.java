package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RepositoryCheckoutPort;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Fetches the states of deliveries with git and reads their YAML files from the copies.
 */
public final class DeploymentSourcesAdapter implements DeploymentSourcesPort {

    /** Largest file read as a definition; larger ones are no definitions. */
    private static final long LARGEST_FILE = 2L * 1024 * 1024;

    private final RepositoryCheckoutPort checkout;

    /**
     * Creates the adapter.
     *
     * @param checkout fetching of repositories
     */
    public DeploymentSourcesAdapter(final RepositoryCheckoutPort checkout) {
        this.checkout = checkout;
    }

    /** {@inheritDoc}. */
    @Override
    public FetchedState fetch(final String repository, final String ref, final Path checkouts, final boolean fetch,
            final Duration timeout) {
        return checkout.checkoutRef(repository, ref, checkouts, fetch, timeout);
    }

    /** {@inheritDoc}. */
    @Override
    public List<DefinitionFiles.File> files(final Path directory, final List<String> paths) {
        final TreeMap<String, DefinitionFiles.File> found = new TreeMap<>();
        final List<Path> starts = new ArrayList<>();
        if (paths.isEmpty()) {
            starts.add(directory);
        } else {
            paths.forEach(path -> starts.add(directory.resolve(path).normalize()));
        }
        for (final Path start : starts) {
            if (!start.startsWith(directory) || !Files.exists(start)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(start)) {
                for (final Path file : walk.filter(Files::isRegularFile).filter(DeploymentSourcesAdapter::yaml)
                    .toList()) {
                    final String relative = directory.relativize(file).toString().replace('\\', '/');
                    if (relative.startsWith(".git/") || Files.size(file) > LARGEST_FILE) {
                        continue;
                    }
                    found.put(relative, new DefinitionFiles.File(relative, Files.readString(file,
                        StandardCharsets.UTF_8)));
                }
            } catch (final IOException | UncheckedIOException e) {
                // an unreadable folder holds no definitions
            }
        }
        return List.copyOf(found.values());
    }

    /** {@inheritDoc}. */
    @Override
    public Optional<String> read(final Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    private static boolean yaml(final Path file) {
        final String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yaml") || name.endsWith(".yml");
    }
}
