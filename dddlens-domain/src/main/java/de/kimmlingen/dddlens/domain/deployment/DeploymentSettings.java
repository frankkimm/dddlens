package de.kimmlingen.dddlens.domain.deployment;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What the workspace file says about deliveries: where definitions and charts are read from, how addresses of
 * repositories are reached, how environments are named, and which images and charts belong to an application.
 *
 * @param sources      repositories with definitions or charts, in the order of the file
 * @param repositories mappings of addresses of repositories, in the order of the file
 * @param environments naming of the environments
 * @param timeout      time limit per chart
 * @param tool         installed rendering tool to fall back on; {@code null} to search for one
 * @param catalogs     further files of the catalogue besides those of the applications, as written
 * @param hints             per application the images and charts that belong to it
 * @param buildDependencies whether a run fetches the charts a chart depends on that are not in its folder, as
 *                          {@code helm dependency build} does; this contacts the repositories the charts name
 */
public record DeploymentSettings(List<Source> sources, List<RepositoryMapping> repositories,
        EnvironmentNaming environments, Duration timeout, Path tool, List<String> catalogs, Map<String, Hints> hints,
        boolean buildDependencies) {

    /** No deliveries named. */
    public static final DeploymentSettings NONE = new DeploymentSettings(null, null, null, null, null, null, null);

    /** Time limit for fetching the dependencies of one chart during a run: short, so that a run without network
     * access is not held up. */
    public static final Duration DEPENDENCY_TIMEOUT = Duration.ofSeconds(30);

    /**
     * Copies.
     *
     * @param sources      {@code null} becomes empty
     * @param repositories {@code null} becomes empty
     * @param environments {@code null} becomes {@link EnvironmentNaming#DEFAULT}
     * @param timeout      {@code null} becomes {@link ChartRequest#DEFAULT_TIMEOUT}
     * @param tool         tool or {@code null}
     * @param catalogs     {@code null} becomes empty
     * @param hints        {@code null} becomes empty
     * @param buildDependencies whether runs fetch missing dependencies of charts
     */
    public DeploymentSettings {
        sources = sources == null ? List.of() : List.copyOf(sources);
        repositories = repositories == null ? List.of() : List.copyOf(repositories);
        environments = environments == null ? EnvironmentNaming.DEFAULT : environments;
        timeout = timeout == null ? ChartRequest.DEFAULT_TIMEOUT : timeout;
        catalogs = catalogs == null ? List.of() : List.copyOf(catalogs);
        hints = hints == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(hints));
    }

    /**
     * Settings that fetch missing dependencies of charts, as the workspace file does by default.
     *
     * @param sources      {@code null} becomes empty
     * @param repositories {@code null} becomes empty
     * @param environments {@code null} becomes {@link EnvironmentNaming#DEFAULT}
     * @param timeout      {@code null} becomes {@link ChartRequest#DEFAULT_TIMEOUT}
     * @param tool         tool or {@code null}
     * @param catalogs     {@code null} becomes empty
     * @param hints        {@code null} becomes empty
     */
    public DeploymentSettings(final List<Source> sources, final List<RepositoryMapping> repositories,
            final EnvironmentNaming environments, final Duration timeout, final Path tool, final List<String> catalogs,
            final Map<String, Hints> hints) {
        this(sources, repositories, environments, timeout, tool, catalogs, hints, true);
    }

    /**
     * The same settings with fetching of missing dependencies of charts switched on or off.
     *
     * @param build {@code true} to fetch them during runs
     * @return the settings
     */
    public DeploymentSettings withBuildDependencies(final boolean build) {
        return new DeploymentSettings(sources, repositories, environments, timeout, tool, catalogs, hints, build);
    }

    /**
     * Whether the workspace names deliveries.
     *
     * @return {@code true} with at least one source
     */
    public boolean enabled() {
        return !sources.isEmpty();
    }

    /**
     * Whether there is anything to read: deliveries, files of the catalogue or hints.
     *
     * @return {@code true} if so
     */
    public boolean any() {
        return enabled() || !catalogs.isEmpty();
    }

    /**
     * The address a repository is reached at: the longest matching prefix replaced, else the address itself.
     *
     * @param address address as written in a definition
     * @return the address to fetch from
     */
    public String reach(final String address) {
        Objects.requireNonNull(address, "address");
        return repositories.stream().filter(mapping -> address.startsWith(mapping.from()))
            .max(Comparator.comparingInt(mapping -> mapping.from().length()))
            .map(mapping -> mapping.to() + address.substring(mapping.from().length())).orElse(address);
    }

    /**
     * The hints of an application.
     *
     * @param application name of the application
     * @return its hints, if any
     */
    public Optional<Hints> hints(final String application) {
        return Optional.ofNullable(hints.get(application));
    }

    /**
     * A repository with definitions of deliveries, or with charts delivered without a definition.
     *
     * @param repository address or local path
     * @param ref        branch, tag or commit; {@code null} becomes {@code main}
     * @param paths      folders or files with definitions; empty for the whole repository
     * @param charts     charts delivered without a definition
     */
    public record Source(String repository, String ref, List<String> paths, List<ChartSetting> charts) {

        /**
         * Validates and copies.
         *
         * @param repository not blank
         * @param ref        ref or {@code null}
         * @param paths      {@code null} becomes empty
         * @param charts     {@code null} becomes empty
         */
        public Source {
            if (repository == null || repository.isBlank()) {
                throw new IllegalArgumentException("a source of deliveries needs a repository");
            }
            ref = ref == null || ref.isBlank() ? "main" : ref;
            paths = paths == null ? List.of() : List.copyOf(paths);
            charts = charts == null ? List.of() : List.copyOf(charts);
        }
    }

    /**
     * A chart delivered without a definition.
     *
     * @param path         path of the chart in its repository
     * @param environments the environments it is delivered to
     */
    public record ChartSetting(String path, List<ChartEnvironment> environments) {

        /**
         * Validates and copies.
         *
         * @param path         not blank
         * @param environments {@code null} becomes empty
         */
        public ChartSetting {
            if (path == null || path.isBlank()) {
                throw new IllegalArgumentException("a chart needs a path");
            }
            environments = environments == null ? List.of() : List.copyOf(environments);
        }
    }

    /**
     * An environment a chart without definition is delivered to.
     *
     * @param name      name of the environment
     * @param namespace namespace; {@code null} becomes the name
     * @param values    files of values in their order, paths in the repository of the chart
     */
    public record ChartEnvironment(String name, String namespace, List<String> values) {

        /**
         * Validates and copies.
         *
         * @param name      not blank
         * @param namespace namespace or {@code null}
         * @param values    {@code null} becomes empty
         */
        public ChartEnvironment {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("an environment needs a name");
            }
            namespace = namespace == null || namespace.isBlank() ? name : namespace;
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /**
     * A mapping of addresses of repositories.
     *
     * @param from prefix of the address as written in definitions
     * @param to   replacement: an address or a local path
     */
    public record RepositoryMapping(String from, String to) {

        /**
         * Validates.
         *
         * @param from not blank
         * @param to   not {@code null}
         */
        public RepositoryMapping {
            if (from == null || from.isBlank()) {
                throw new IllegalArgumentException("a mapping needs a prefix");
            }
            Objects.requireNonNull(to, "to");
        }
    }

    /**
     * Images and charts that belong to an application.
     *
     * @param images names of images without registry and state
     * @param charts paths or names of charts
     */
    public record Hints(List<String> images, List<String> charts) {

        /**
         * Copies.
         *
         * @param images {@code null} becomes empty
         * @param charts {@code null} becomes empty
         */
        public Hints {
            images = images == null ? List.of() : List.copyOf(images);
            charts = charts == null ? List.of() : List.copyOf(charts);
        }
    }
}
