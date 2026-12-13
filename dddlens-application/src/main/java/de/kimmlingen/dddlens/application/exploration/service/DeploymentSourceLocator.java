package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.export.ExportedDeployment;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Finds a file in the copy of a repository that the last run fetched for the deliveries. Only repositories and
 * states named by the deliveries count, only existing copies are used, and no path leads out of its copy.
 */
public final class DeploymentSourceLocator {

    private final DeploymentSourcesPort copies;

    /**
     * Creates the locator.
     *
     * @param copies the copies of the repositories
     */
    public DeploymentSourceLocator(final DeploymentSourcesPort copies) {
        this.copies = Objects.requireNonNull(copies, "copies");
    }

    /**
     * Finds the file.
     *
     * @param snapshot   the open workspace
     * @param repository address of the repository as named in the deliveries
     * @param ref        branch, tag or commit as named
     * @param path       the file in the repository
     * @return the file in the copy and the commit of the copy
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for a repository or state the
     *                          deliveries do not name, a missing copy or a path outside the copy
     */
    public Located locate(final WorkspaceSnapshot snapshot, final String repository, final String ref,
            final String path) {
        if (repository == null || path == null || path.isBlank()) {
            throw unknown("file of the deliveries");
        }
        final String state = ref == null ? "" : ref;
        final ExportedDeployment deployment = snapshot.system() == null ? ExportedDeployment.NONE
            : snapshot.system().deployment();
        if (!named(deployment.model()).contains(key(repository, state))) {
            throw unknown("repository " + repository + " at " + state);
        }
        final DeploymentSettings settings = snapshot.workspace().deployment();
        final FetchedState fetched = copies.fetch(settings.reach(repository), state, snapshot.workspace()
            .checkouts(), false, settings.timeout());
        if (!fetched.available()) {
            throw unknown("copy of " + repository + " at " + state);
        }
        final Path root = fetched.directory().toAbsolutePath().normalize();
        final Path file = root.resolve(path.replace('\\', '/')).normalize();
        if (!file.startsWith(root) || file.equals(root) || file.startsWith(root.resolve(".git"))) {
            throw unknown("file " + path + " of " + repository);
        }
        return new Located(file, fetched.commit().isEmpty() ? null : fetched.commit());
    }

    /**
     * The repositories and states the deliveries name.
     *
     * @param model the deliveries
     * @return address and state, joined by {@code |}
     */
    static Set<String> named(final DeploymentModel model) {
        final Set<String> result = new HashSet<>();
        for (final Delivery delivery : model.deliveries()) {
            result.add(key(delivery.chart().repository(), delivery.chart().ref()));
            delivery.values().forEach(values -> result.add(key(values.repository(), values.ref())));
        }
        for (final DeliveryDefinition definition : model.definitions()) {
            if (definition.origin() != null && definition.origin().repository() != null) {
                result.add(key(definition.origin().repository(), definition.origin().ref()));
            }
        }
        return result;
    }

    private static String key(final String repository, final String ref) {
        return repository + "|" + (ref == null ? "" : ref);
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }

    /**
     * A file in a copy.
     *
     * @param file   the file
     * @param commit the commit of the copy; {@code null} if not known
     */
    public record Located(Path file, String commit) {
    }
}
