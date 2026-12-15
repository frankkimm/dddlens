package de.kimmlingen.dddlens.launcher;

import eu.maveniverse.maven.mima.context.Context;
import eu.maveniverse.maven.mima.context.ContextOverrides;
import eu.maveniverse.maven.mima.context.Runtimes;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactDescriptorRequest;
import org.eclipse.aether.resolution.ArtifactDescriptorResult;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.resolution.DependencyResult;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;

/**
 * Resolves through Maven with the settings of the user, as dddlens resolves its renderers: mirrors, proxies,
 * servers with their credentials and the repositories of active profiles from {@code settings.xml}, the local
 * repository of the settings of this computer. A bundled repository (the offline archive, the image) joins the local
 * repository as its read-only tail, so that nothing is fetched that lies there, even with a mirror for everything.
 * The dependency management of the requested POM applies to the whole graph, so that the class path is the one
 * Maven builds for the module.
 */
public final class MavenResolution implements Resolution {

    /** Configuration property of the Maven resolver with the read-only tail of the local repository. */
    static final String TAIL = "maven.repo.local.tail";

    private final Path localRepository;

    private final Path settings;

    private final Path bundled;

    private final String tail;

    /**
     * Creates the resolution.
     *
     * @param localRepository the local repository, or {@code null} for the one of the Maven settings
     * @param settings        the settings file of Maven, or {@code null} for {@code ~/.m2/settings.xml}
     * @param bundled         a bundled repository, or {@code null}
     * @param tail            a tail of the local repository the start gives ({@value #TAIL}), or {@code null}
     */
    public MavenResolution(final Path localRepository, final Path settings, final Path bundled, final String tail) {
        this.localRepository = localRepository;
        this.settings = settings;
        this.bundled = bundled;
        this.tail = tail == null || tail.isBlank() ? null : tail.strip();
    }

    /**
     * The tail of the local repository for a bundled repository and a tail the start gives.
     *
     * @param bundled the bundled repository, or {@code null}
     * @param tail    the tail of the start, or {@code null}
     * @return the bundled repository first, then the tail of the start; {@code null} if neither is given
     */
    static String tail(final Path bundled, final String tail) {
        final List<String> parts = new ArrayList<>();
        if (bundled != null) {
            parts.add(bundled.toAbsolutePath().normalize().toString());
        }
        if (tail != null && !tail.isBlank()) {
            parts.add(tail.strip());
        }
        return parts.isEmpty() ? null : String.join(",", parts);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String origin() {
        return "local " + (localRepository == null ? "of the Maven settings" : localRepository) + "; bundled "
            + (bundled == null ? "none" : bundled.toAbsolutePath().normalize());
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> resolve(final String coordinate) throws LauncherException {
        try (Context context = Runtimes.INSTANCE.getRuntime().create(overrides())) {
            final RepositorySystem system = context.repositorySystem();
            final RepositorySystemSession session = context.repositorySystemSession();
            final Artifact root = new DefaultArtifact(coordinate);
            final List<RemoteRepository> repositories = context.remoteRepositories();
            final ArtifactDescriptorResult descriptor = system.readArtifactDescriptor(session,
                new ArtifactDescriptorRequest(root, repositories, null));
            final CollectRequest collect = new CollectRequest();
            collect.setRoot(new Dependency(root, JavaScopes.RUNTIME));
            final Map<String, Dependency> managed = new LinkedHashMap<>();
            descriptor.getManagedDependencies().forEach(dependency -> managed.putIfAbsent(key(dependency.getArtifact()),
                dependency));
            collect.setManagedDependencies(List.copyOf(managed.values()));
            collect.setRepositories(repositories);
            final DependencyResult result = system.resolveDependencies(session,
                new DependencyRequest(collect, DependencyFilterUtils.classpathFilter(JavaScopes.RUNTIME)));
            final List<Path> jars = new ArrayList<>();
            for (final ArtifactResult artifact : result.getArtifactResults()) {
                if (artifact.getArtifact() != null && artifact.getArtifact().getFile() != null
                    && !"pom".equals(artifact.getArtifact().getExtension())) {
                    jars.add(artifact.getArtifact().getFile().toPath().toAbsolutePath());
                }
            }
            return List.copyOf(jars);
        } catch (final DependencyResolutionException e) {
            throw new LauncherException(LauncherException.FAILED, missing(coordinate, e), e);
        } catch (final Exception e) {
            throw new LauncherException(LauncherException.FAILED, "dddlens cannot load the libraries of "
                + coordinate + ": " + innermost(e), e);
        }
    }

    private ContextOverrides overrides() {
        final ContextOverrides.Builder builder = ContextOverrides.create().withUserSettings(true);
        if (settings != null) {
            builder.withUserSettingsXmlOverride(settings.toAbsolutePath());
        }
        if (localRepository != null) {
            builder.withLocalRepositoryOverride(localRepository.toAbsolutePath());
        }
        final String chain = tail(bundled, tail);
        if (chain != null) {
            final Map<String, String> properties = new LinkedHashMap<>();
            properties.put(TAIL, chain);
            builder.userProperties(properties);
        }
        return builder.build();
    }

    private static String key(final Artifact artifact) {
        return artifact.getGroupId() + ":" + artifact.getArtifactId() + ":" + artifact.getClassifier() + ":"
            + artifact.getExtension();
    }

    /**
     * The message of a failed resolution: each library that is missing with the reason, which names the
     * repositories asked by their id and URL.
     */
    private static String missing(final String coordinate, final DependencyResolutionException e) {
        final StringBuilder message = new StringBuilder("dddlens cannot load the libraries of ").append(coordinate);
        boolean named = false;
        if (e.getResult() != null) {
            for (final ArtifactResult artifact : e.getResult().getArtifactResults()) {
                if (!artifact.isResolved()) {
                    named = true;
                    message.append(System.lineSeparator()).append("  missing ").append(artifact.getRequest()
                        .getArtifact());
                    artifact.getExceptions().forEach(cause -> message.append(System.lineSeparator()).append("    ")
                        .append(cause.getMessage()));
                }
            }
        }
        if (!named) {
            message.append(": ").append(innermost(e));
        }
        return message.toString();
    }

    private static String innermost(final Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        final String text = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        return e == cause || e.getMessage() == null ? text : e.getMessage() + " (" + text + ")";
    }
}
