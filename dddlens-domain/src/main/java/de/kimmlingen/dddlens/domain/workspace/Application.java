package de.kimmlingen.dddlens.domain.workspace;

import de.kimmlingen.dddlens.domain.context.Classification;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * An application documented in a workspace: a bounded context whose classes come from Maven artifacts, from a
 * project directory or from a fetched repository.
 *
 * @param name       unique name; used as default folder name
 * @param version    version of all artifacts without an own version; {@code null} if every artifact has one
 * @param analysis   analysed artifacts in the order of the workspace file; empty with a project for all its
 *                   analysable modules
 * @param classpath  further artifacts that only resolve types
 * @param configFile absolute path of the configuration ({@code dddlens.yaml})
 * @param output     output directory
 * @param build      build before the analysis; {@code null} without build
 * @param strict     {@code true} to raise strict-capable warnings to errors
 * @param pathPrefix     path prefix under which other applications reach this one, or {@code null}
 * @param classification declared classification of the application, or {@code null}
 * @param project        project directory or repository and the choice between classes and sources
 * @param basePackage    base package the analysis takes instead of determining it, or {@code null}
 * @param system         the system the application belongs to, e.g. a product system of the catalogue, or {@code null}
 */
public record Application(String name, String version, List<ArtifactCoordinate> analysis,
        List<ArtifactCoordinate> classpath, Path configFile, OutputLocation output, Build build, boolean strict,
        String pathPrefix, Classification classification, ProjectSource project, String basePackage, String system) {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._\\-]+");

    /**
     * Validates the application and removes artifacts from the class path that are analysed anyway.
     *
     * @param name       name; letters, digits, {@code . _ -}, not {@code .} or {@code ..}
     * @param version    version or {@code null}; a blank version counts as missing
     * @param analysis   at least one artifact unless a project is known; without a project each needs a version
     *                   unless the application has one
     * @param classpath  artifacts or {@code null}; same version rule, duplicates removed
     * @param configFile absolute configuration file
     * @param output     output directory
     * @param build      build or {@code null}
     * @param strict     strict mode
     * @param pathPrefix path prefix or {@code null}; blank becomes {@code null}
     * @param classification classification or {@code null}
     * @param project    project or {@code null} for {@link ProjectSource#NONE}; {@code sources} needs a project
     *                   directory, a repository or a build directory
     * @param basePackage base package or {@code null}; blank becomes {@code null}
     * @param system     system or {@code null}; blank becomes {@code null}, same characters as the name
     */
    public Application {
        system = SystemName.checked(system, "application " + name);
        basePackage = basePackage == null || basePackage.isBlank() ? null : basePackage.strip();
        if (name == null || !NAME.matcher(name).matches() || ".".equals(name) || "..".equals(name)) {
            throw new IllegalArgumentException("invalid application name '" + name + "'");
        }
        if (version != null && version.isBlank()) {
            version = null;
        }
        project = project == null ? ProjectSource.NONE : project;
        final boolean located = project.hasProject() || build != null;
        if ((analysis == null || analysis.isEmpty()) && !located) {
            throw new IllegalArgumentException("application " + name
                + " needs at least one artifact under analysis, a project directory, a repository or a build");
        }
        if (project.selection() == SourceSelection.SOURCES && !located) {
            throw new IllegalArgumentException("application " + name
                + ": source sources needs a project directory, a repository or a build directory");
        }
        analysis = withoutDuplicates(analysis == null ? List.of() : analysis, Set.of());
        classpath = withoutDuplicates(classpath == null ? List.of() : classpath,
            analysis.stream().map(ArtifactCoordinate::key).toList());
        if (!project.hasProject()) {
            requireVersions(name, version, analysis);
            requireVersions(name, version, classpath);
        }
        Objects.requireNonNull(configFile, "configFile");
        if (!configFile.isAbsolute()) {
            throw new IllegalArgumentException("configuration file must be absolute: " + configFile);
        }
        configFile = configFile.normalize();
        Objects.requireNonNull(output, "output");
        pathPrefix = pathPrefix == null || pathPrefix.isBlank() ? null : pathPrefix.strip();
    }

    /**
     * Creates an application without system.
     *
     * @param name           name
     * @param version        version or {@code null}
     * @param analysis       analysed artifacts
     * @param classpath      class path artifacts or {@code null}
     * @param configFile     absolute configuration file
     * @param output         output directory
     * @param build          build or {@code null}
     * @param strict         strict mode
     * @param pathPrefix     path prefix or {@code null}
     * @param classification classification or {@code null}
     * @param project        project or {@code null}
     * @param basePackage    base package or {@code null}
     */
    public Application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath, final Path configFile, final OutputLocation output,
            final Build build, final boolean strict, final String pathPrefix, final Classification classification,
            final ProjectSource project, final String basePackage) {
        this(name, version, analysis, classpath, configFile, output, build, strict, pathPrefix, classification,
            project, basePackage, null);
    }

    /**
     * Creates an application whose analysis determines the base package itself.
     *
     * @param name           name
     * @param version        version or {@code null}
     * @param analysis       analysed artifacts
     * @param classpath      class path artifacts or {@code null}
     * @param configFile     absolute configuration file
     * @param output         output directory
     * @param build          build or {@code null}
     * @param strict         strict mode
     * @param pathPrefix     path prefix or {@code null}
     * @param classification classification or {@code null}
     * @param project        project or {@code null}
     */
    public Application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath, final Path configFile, final OutputLocation output,
            final Build build, final boolean strict, final String pathPrefix, final Classification classification,
            final ProjectSource project) {
        this(name, version, analysis, classpath, configFile, output, build, strict, pathPrefix, classification,
            project, null);
    }

    /**
     * Creates an application whose artifacts come from the repository, as before.
     *
     * @param name           name
     * @param version        version or {@code null}
     * @param analysis       analysed artifacts
     * @param classpath      class path artifacts or {@code null}
     * @param configFile     absolute configuration file
     * @param output         output directory
     * @param build          build or {@code null}
     * @param strict         strict mode
     * @param pathPrefix     path prefix or {@code null}
     * @param classification classification or {@code null}
     */
    public Application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath, final Path configFile, final OutputLocation output,
            final Build build, final boolean strict, final String pathPrefix, final Classification classification) {
        this(name, version, analysis, classpath, configFile, output, build, strict, pathPrefix, classification,
            null);
    }

    /**
     * Project directory of the application: the named directory, the copy of a fetched repository, or the build
     * directory when the sources are requested or no artifact is named. Without any of these the artifacts come
     * from the repository as before.
     *
     * @param checkouts folder for fetched repositories
     * @return the project directory, or empty
     */
    public Optional<Path> projectDirectory(final Path checkouts) {
        final Optional<Path> named = project.projectDirectory(checkouts);
        if (named.isPresent()) {
            return named;
        }
        if (build != null && (project.selection() == SourceSelection.SOURCES || analysis.isEmpty())) {
            return Optional.of(build.directory());
        }
        return Optional.empty();
    }

    /**
     * Creates an application without classification.
     *
     * @param name       name
     * @param version    version or {@code null}
     * @param analysis   analysed artifacts
     * @param classpath  class path artifacts or {@code null}
     * @param configFile absolute configuration file
     * @param output     output directory
     * @param build      build or {@code null}
     * @param strict     strict mode
     * @param pathPrefix path prefix or {@code null}
     */
    public Application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath, final Path configFile, final OutputLocation output,
            final Build build, final boolean strict, final String pathPrefix) {
        this(name, version, analysis, classpath, configFile, output, build, strict, pathPrefix, null);
    }

    /**
     * Creates an application without path prefix.
     *
     * @param name       name
     * @param version    version or {@code null}
     * @param analysis   analysed artifacts
     * @param classpath  class path artifacts or {@code null}
     * @param configFile absolute configuration file
     * @param output     output directory
     * @param build      build or {@code null}
     * @param strict     strict mode
     */
    public Application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath, final Path configFile, final OutputLocation output,
            final Build build, final boolean strict) {
        this(name, version, analysis, classpath, configFile, output, build, strict, null);
    }

    /**
     * Analysed artifacts with the version of the application filled in.
     *
     * @return artifacts, each with a version
     */
    public List<ArtifactCoordinate> resolvedAnalysis() {
        return analysis.stream().map(coordinate -> coordinate.withDefaultVersion(version)).toList();
    }

    /**
     * Class path artifacts with the version of the application filled in.
     *
     * @return artifacts, each with a version
     */
    public List<ArtifactCoordinate> resolvedClasspath() {
        return classpath.stream().map(coordinate -> coordinate.withDefaultVersion(version)).toList();
    }

    /**
     * Whether a build runs before the analysis.
     *
     * @return {@code true} with a build
     */
    public boolean hasBuild() {
        return build != null;
    }

    /**
     * The same application in a copy of a state of its repository: project directory, configuration file and build
     * directory move to the same places inside the copy if they lie inside the repository; the output goes where the
     * caller says.
     *
     * @param repository root of the repository of the project directory
     * @param copy       root of the copy of the state
     * @param target     output of the run in the copy
     * @return the application in the copy
     */
    public Application inCopy(final Path repository, final Path copy, final OutputLocation target) {
        final Path root = repository.toAbsolutePath().normalize();
        final Path directory = project.directory() == null ? copy : moved(project.directory(), root, copy);
        final Build moved = build == null ? null
            : new Build(moved(build.directory(), root, copy), build.command(), build.timeout());
        return new Application(name, version, analysis, classpath, moved(configFile, root, copy), target, moved, strict,
            pathPrefix, classification, project.inCopy(directory), basePackage, system);
    }

    /**
     * Returns the application with another configuration file, e.g. the current one for a state of the code that had
     * none yet.
     *
     * @param file absolute configuration file
     * @return the application with that configuration
     */
    public Application withConfigFile(final Path file) {
        return new Application(name, version, analysis, classpath, file, output, build, strict, pathPrefix,
            classification, project, basePackage, system);
    }

    private static Path moved(final Path path, final Path root, final Path copy) {
        final Path absolute = path.toAbsolutePath().normalize();
        return absolute.startsWith(root) ? copy.resolve(root.relativize(absolute)).normalize() : path;
    }

    private static List<ArtifactCoordinate> withoutDuplicates(final List<ArtifactCoordinate> coordinates,
            final Collection<String> excludedKeys) {
        final Set<String> keys = new LinkedHashSet<>(excludedKeys);
        final List<ArtifactCoordinate> result = new ArrayList<>();
        for (final ArtifactCoordinate coordinate : coordinates) {
            if (keys.add(Objects.requireNonNull(coordinate, "coordinate").key())) {
                result.add(coordinate);
            }
        }
        return List.copyOf(result);
    }

    private static void requireVersions(final String name, final String version,
            final List<ArtifactCoordinate> coordinates) {
        if (version != null) {
            return;
        }
        for (final ArtifactCoordinate coordinate : coordinates) {
            if (!coordinate.hasVersion()) {
                throw new IllegalArgumentException("artifact " + coordinate + " of application " + name
                    + " has no version and the application none either");
            }
        }
    }
}
