package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import eu.maveniverse.maven.mima.context.Context;

import eu.maveniverse.maven.mima.context.Runtime;
import eu.maveniverse.maven.mima.context.Runtimes;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactDescriptorException;
import org.eclipse.aether.resolution.ArtifactDescriptorRequest;
import org.eclipse.aether.resolution.ArtifactDescriptorResult;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.resolution.DependencyResult;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;

/**
 * Resolves artifacts with MIMA. Outside Maven the user's settings apply (local repository, mirrors, servers,
 * repositories of active profiles); inside a Maven goal MIMA uses the running Maven session. Compile and runtime
 * dependencies are resolved transitively with Maven's conflict resolution.
 *
 * <p>The dependency management of the requested artifacts (including imported BOMs) and the repositories their POMs
 * declare apply to the whole resolution, as they do in a module of the same build that depends on these artifacts.
 * Without it, transitive versions would follow the POMs of the libraries instead of the BOM of the application.
 */
public class MimaArtifactResolutionAdapter implements ArtifactResolutionPort {

    private final Supplier<Runtime> runtime;

    /**
     * Creates the adapter with the runtime MIMA picks from the class path.
     */
    public MimaArtifactResolutionAdapter() {
        this(Runtimes.INSTANCE::getRuntime);
    }

    /**
     * Creates the adapter with a given runtime.
     *
     * @param runtime supplier of the MIMA runtime
     */
    MimaArtifactResolutionAdapter(final Supplier<Runtime> runtime) {
        this.runtime = runtime;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AnalysisInput resolve(final List<ArtifactCoordinate> analysis, final List<ArtifactCoordinate> classpath,
            final RepositorySettings repository) {
        final List<ArtifactCoordinate> all = new ArrayList<>(analysis);
        all.addAll(classpath);
        try (Context context = runtime.get().create(MimaContexts.overrides(repository))) {
            final RepositorySystem system = context.repositorySystem();
            final RepositorySystemSession session = context.repositorySystemSession();
            final CollectRequest collect = new CollectRequest();
            final Map<String, Dependency> managed = new LinkedHashMap<>();
            final List<RemoteRepository> repositories = new ArrayList<>(context.remoteRepositories());
            for (int index = 0; index < repository.remotes().size(); index++) {
                repositories.add(new RemoteRepository.Builder("further-" + (index + 1), "default",
                    repository.remotes().get(index)).build());
            }
            for (final ArtifactCoordinate coordinate : all) {
                final ArtifactDescriptorResult descriptor = descriptor(system, session, repositories, coordinate);
                descriptor.getManagedDependencies().forEach(dependency -> managed.putIfAbsent(key(dependency),
                    dependency));
                repositories.addAll(descriptor.getRepositories());
                collect.addDependency(new Dependency(artifact(coordinate), JavaScopes.RUNTIME));
            }
            collect.setManagedDependencies(List.copyOf(managed.values()));
            collect.setRepositories(system.newResolutionRepositories(session, repositories));
            final DependencyResult result = system.resolveDependencies(session,
                new DependencyRequest(collect, DependencyFilterUtils.classpathFilter(JavaScopes.RUNTIME)));
            return split(analysis, result.getArtifactResults());
        } catch (final DependencyResolutionException e) {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS,
                "Cannot resolve " + unresolved(e, all) + ": " + rootMessage(e), e);
        } catch (final DddlensException e) {
            throw e;
        } catch (final RuntimeException e) {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS,
                "Cannot resolve " + all + ": " + rootMessage(e), e);
        }
    }

    private static ArtifactDescriptorResult descriptor(final RepositorySystem system,
            final RepositorySystemSession session, final List<RemoteRepository> repositories,
            final ArtifactCoordinate coordinate) {
        try {
            return system.readArtifactDescriptor(session,
                new ArtifactDescriptorRequest(artifact(coordinate), List.copyOf(repositories), null));
        } catch (final ArtifactDescriptorException e) {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS,
                "Cannot resolve " + coordinate + ": " + rootMessage(e), e);
        }
    }

    private static String key(final Dependency dependency) {
        final Artifact artifact = dependency.getArtifact();
        return artifact.getGroupId() + ":" + artifact.getArtifactId() + ":" + artifact.getExtension() + ":"
            + artifact.getClassifier();
    }

    private static AnalysisInput split(final List<ArtifactCoordinate> analysis, final List<ArtifactResult> results) {
        final Set<String> analysed = new LinkedHashSet<>();
        analysis.forEach(coordinate -> analysed.add(coordinate.key()));
        final Map<String, Path> analysedFiles = new LinkedHashMap<>();
        final Set<Path> classpath = new LinkedHashSet<>();
        for (final ArtifactResult result : results) {
            final Artifact artifact = result.getArtifact();
            // Dependencies of type pom (e.g. org.graalvm.polyglot:js-community) only bring their own dependencies;
            // their file is a POM, not an archive of classes.
            if (artifact == null || artifact.getFile() == null || "pom".equals(artifact.getExtension())) {
                continue;
            }
            final String key = artifact.getGroupId() + ":" + artifact.getArtifactId();
            final Path file = artifact.getFile().toPath();
            if (analysed.contains(key)) {
                analysedFiles.putIfAbsent(key, file);
            } else {
                classpath.add(file);
            }
        }
        final List<Path> entries = new ArrayList<>();
        for (final String key : analysed) {
            final Path file = analysedFiles.get(key);
            if (file == null) {
                throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS,
                    "Cannot resolve " + key + ": no archive in the dependency result");
            }
            entries.add(file);
        }
        return new AnalysisInput(entries, List.copyOf(classpath));
    }

    private static Artifact artifact(final ArtifactCoordinate coordinate) {
        return new DefaultArtifact(coordinate.groupId(), coordinate.artifactId(), "jar", coordinate.version());
    }

    private static List<String> unresolved(final DependencyResolutionException e,
            final List<ArtifactCoordinate> requested) {
        final List<String> missing = new ArrayList<>();
        if (e.getResult() != null) {
            for (final ArtifactResult result : e.getResult().getArtifactResults()) {
                if (!result.isResolved() && result.getRequest() != null) {
                    missing.add(result.getRequest().getArtifact().toString());
                }
            }
        }
        return missing.isEmpty() ? requested.stream().map(ArtifactCoordinate::toString).toList() : missing;
    }

    private static String rootMessage(final Throwable e) {
        return MimaContexts.rootMessage(e);
    }
}
