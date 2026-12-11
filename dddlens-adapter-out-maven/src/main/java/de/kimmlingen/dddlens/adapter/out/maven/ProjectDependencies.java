package de.kimmlingen.dddlens.adapter.out.maven;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.resolution.DependencyResult;

/**
 * Resolves the dependencies of a project outside the project with their transitive dependencies, as far as they can
 * be resolved; whatever cannot be resolved is named instead of failing the whole project.
 *
 * @param files      resolved archives, without POMs
 * @param unresolved coordinates that could not be resolved
 */
record ProjectDependencies(List<Path> files, List<String> unresolved) {

    /**
     * Copies the lists.
     *
     * @param files      archives
     * @param unresolved coordinates
     */
    ProjectDependencies {
        files = List.copyOf(files);
        unresolved = List.copyOf(unresolved);
    }

    /**
     * Resolves the dependencies with their transitive dependencies.
     *
     * @param system       repository system
     * @param session      session with the settings of the user
     * @param repositories remote repositories of the settings and of the project
     * @param dependencies direct dependencies, each with a version
     * @param managed      managed versions, e.g. of imported BOMs
     * @param unresolved   coordinates already known not to be resolvable; they lead the list of the result
     * @return the archives and the coordinates that could not be resolved
     */
    static ProjectDependencies resolve(final RepositorySystem system, final RepositorySystemSession session,
            final List<RemoteRepository> repositories, final List<Dependency> dependencies,
            final List<Dependency> managed, final List<String> unresolved) {
        final CollectRequest collect = new CollectRequest();
        dependencies.forEach(collect::addDependency);
        collect.setManagedDependencies(List.copyOf(managed));
        collect.setRepositories(system.newResolutionRepositories(session, repositories));
        List<ArtifactResult> results;
        try {
            final DependencyResult result = system.resolveDependencies(session, new DependencyRequest(collect, null));
            results = result.getArtifactResults();
        } catch (final DependencyResolutionException e) {
            results = e.getResult() == null ? List.of() : e.getResult().getArtifactResults();
        }
        final Set<Path> files = new LinkedHashSet<>();
        final List<String> missing = new ArrayList<>(unresolved);
        for (final ArtifactResult result : results) {
            final Artifact artifact = result.getArtifact();
            if (artifact != null && artifact.getFile() != null) {
                if (!"pom".equals(artifact.getExtension())) {
                    files.add(artifact.getFile().toPath());
                }
            } else if (result.getRequest() != null) {
                missing.add(result.getRequest().getArtifact().toString());
            }
        }
        return new ProjectDependencies(List.copyOf(files), missing);
    }
}
