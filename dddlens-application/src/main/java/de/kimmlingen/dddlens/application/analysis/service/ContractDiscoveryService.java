package de.kimmlingen.dddlens.application.analysis.service;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiTextPort;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the AsyncAPI descriptions of an application that the workspace does not list yet: files in its project and
 * jars among its dependencies with {@code META-INF/asyncapi.yaml}. Only these are proposed, so that the workspace
 * names nothing that dddlens finds anyway; a file as a path relative to the workspace file, a jar by its Maven
 * coordinate.
 */
public class ContractDiscoveryService {

    private static final String ASYNCAPI_ENTRY = "/meta-inf/asyncapi.";

    private final ApiTextPort texts;

    /**
     * Creates the service.
     *
     * @param texts reading descriptions from files and jars
     */
    public ContractDiscoveryService(final ApiTextPort texts) {
        this.texts = Objects.requireNonNull(texts, "texts");
    }

    /**
     * Proposes the AsyncAPI descriptions of an application the workspace does not list yet.
     *
     * @param workspace   the workspace
     * @param application the name of the application
     * @param project     the folder of its project; {@code null} if unknown
     * @param classpath   the entries of its class path; jars are looked into
     * @return the proposed sources, files before jars; empty if there are none or all are listed
     */
    public List<ApiSource> propose(final Workspace workspace, final String application, final Path project,
            final List<Path> classpath) {
        final Path base = workspace.directory().toAbsolutePath().normalize();
        final Set<Path> knownFiles = new LinkedHashSet<>();
        final Set<String> knownArtifacts = new LinkedHashSet<>();
        for (final ApiSource source : workspace.contracts(application).apis()) {
            switch (source.kind()) {
                case FILE -> knownFiles.add(base.resolve(source.location()).toAbsolutePath().normalize());
                case ARTIFACT -> knownArtifacts.add(groupAndArtifact(source.location()));
                case URL -> {
                    // an address says nothing about files or jars
                }
            }
        }
        final List<ApiSource> proposed = new ArrayList<>();
        if (project != null) {
            for (final Path file : texts.asyncApiFiles(project)) {
                if (!knownFiles.contains(file.toAbsolutePath().normalize())) {
                    proposed.add(new ApiSource(ApiSource.Kind.FILE, relative(base, file)));
                }
            }
        }
        final Set<String> artifacts = new LinkedHashSet<>();
        for (final Path entry : classpath == null ? List.<Path>of() : classpath) {
            final String name = entry.getFileName() == null ? "" : entry.getFileName().toString();
            if (!name.toLowerCase(Locale.ROOT).endsWith(".jar") || texts.descriptions(entry).stream()
                .noneMatch(location -> location.toLowerCase(Locale.ROOT).contains(ASYNCAPI_ENTRY))) {
                continue;
            }
            coordinate(entry).filter(coordinate -> !knownArtifacts.contains(groupAndArtifact(coordinate)))
                .filter(artifacts::add)
                .ifPresent(coordinate -> proposed.add(new ApiSource(ApiSource.Kind.ARTIFACT, coordinate)));
        }
        return proposed;
    }

    /**
     * The Maven coordinate of a jar from its place in a local Maven repository
     * ({@code …/repository/group/path/artifact/version/artifact-version.jar}) or in the Gradle cache
     * ({@code …/files-2.1/group/artifact/version/hash/artifact-version.jar}).
     *
     * @param jar the jar
     * @return {@code group:artifact:version}; empty if the place is neither
     */
    static Optional<String> coordinate(final Path jar) {
        final Path absolute = jar.toAbsolutePath().normalize();
        final int count = absolute.getNameCount();
        if (count < 5) {
            return Optional.empty();
        }
        final String file = absolute.getFileName().toString();
        // Gradle: …/files-2.1/<group>/<artifact>/<version>/<hash>/<file>
        if (count >= 6 && "files-2.1".equals(absolute.getName(count - 6).toString())) {
            final String artifact = absolute.getName(count - 4).toString();
            final String version = absolute.getName(count - 3).toString();
            if (file.startsWith(artifact + "-" + version)) {
                return Optional.of(absolute.getName(count - 5) + ":" + artifact + ":" + version);
            }
            return Optional.empty();
        }
        // Maven: …/repository/<group path>/<artifact>/<version>/<file>
        final String version = absolute.getName(count - 2).toString();
        final String artifact = absolute.getName(count - 3).toString();
        if (!file.startsWith(artifact + "-" + version)) {
            return Optional.empty();
        }
        for (int index = count - 4; index >= 0; index--) {
            if ("repository".equals(absolute.getName(index).toString())) {
                if (index == count - 4) {
                    return Optional.empty();
                }
                final List<String> group = new ArrayList<>();
                for (int part = index + 1; part <= count - 4; part++) {
                    group.add(absolute.getName(part).toString());
                }
                return Optional.of(String.join(".", group) + ":" + artifact + ":" + version);
            }
        }
        return Optional.empty();
    }

    /** {@code group:artifact} of a coordinate, without version. */
    private static String groupAndArtifact(final String coordinate) {
        final String[] parts = coordinate.split(":");
        return parts.length < 2 ? coordinate : parts[0] + ":" + parts[1];
    }

    /** The file relative to the folder of the workspace file, with forward slashes. */
    private static String relative(final Path base, final Path file) {
        try {
            return base.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return file.toAbsolutePath().normalize().toString().replace('\\', '/');
        }
    }
}
