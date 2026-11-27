package de.kimmlingen.dddlens.adapter.out.maven;

import java.util.ArrayList;
import java.util.List;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Repository;
import org.apache.maven.model.building.FileModelSource;
import org.apache.maven.model.building.ModelSource;
import org.apache.maven.model.resolution.ModelResolver;
import org.apache.maven.model.resolution.UnresolvableModelException;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactRequest;
import org.eclipse.aether.resolution.ArtifactResolutionException;

/**
 * Resolves parent and imported POMs that are not part of the project from the repositories of the user and of the
 * models, so that the effective model of a module can be built without building the project.
 */
final class ProjectModelResolver implements ModelResolver {

    private final RepositorySystem system;
    private final RepositorySystemSession session;
    private final List<RemoteRepository> repositories;

    /**
     * Creates the resolver.
     *
     * @param system       repository system
     * @param session      session with the settings of the user
     * @param repositories remote repositories of the settings
     */
    ProjectModelResolver(final RepositorySystem system, final RepositorySystemSession session,
            final List<RemoteRepository> repositories) {
        this.system = system;
        this.session = session;
        this.repositories = new ArrayList<>(repositories);
    }

    /** {@inheritDoc}. */
    @Override
    public ModelSource resolveModel(final String groupId, final String artifactId, final String version)
            throws UnresolvableModelException {
        try {
            final ArtifactRequest request = new ArtifactRequest(new DefaultArtifact(groupId, artifactId, "pom",
                version), system.newResolutionRepositories(session, repositories), null);
            return new FileModelSource(system.resolveArtifact(session, request).getArtifact().getFile());
        } catch (final ArtifactResolutionException | RuntimeException e) {
            throw new UnresolvableModelException(e.getMessage(), groupId, artifactId, version, e);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public ModelSource resolveModel(final Parent parent) throws UnresolvableModelException {
        return resolveModel(parent.getGroupId(), parent.getArtifactId(), parent.getVersion());
    }

    /** {@inheritDoc}. */
    @Override
    public ModelSource resolveModel(final Dependency dependency) throws UnresolvableModelException {
        return resolveModel(dependency.getGroupId(), dependency.getArtifactId(), dependency.getVersion());
    }

    /** {@inheritDoc}. */
    @Override
    public void addRepository(final Repository repository) {
        addRepository(repository, false);
    }

    /** {@inheritDoc}. */
    @Override
    public void addRepository(final Repository repository, final boolean replace) {
        if (repository.getUrl() == null) {
            return;
        }
        final boolean known = repositories.stream().anyMatch(existing -> existing.getId().equals(repository.getId()));
        if (known && !replace) {
            return;
        }
        repositories.removeIf(existing -> existing.getId().equals(repository.getId()));
        repositories.add(remote(repository));
    }

    /** {@inheritDoc}. */
    @Override
    public ModelResolver newCopy() {
        return new ProjectModelResolver(system, session, repositories);
    }

    /**
     * Converts a repository of a model into a remote repository of the resolver.
     *
     * @param repository repository of a POM
     * @return the remote repository
     */
    static RemoteRepository remote(final Repository repository) {
        return new RemoteRepository.Builder(repository.getId(), "default", repository.getUrl()).build();
    }
}
