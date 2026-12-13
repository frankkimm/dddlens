package de.kimmlingen.dddlens.application.rolemodel.model;

import java.nio.file.Path;

/**
 * A further source of process models of an application, besides the entries of its analysis: a file, a folder or an
 * archive, e.g. from the repository of the models of a department.
 *
 * @param label    short name of the source, shown at its models, e.g. {@code models} or a repository with its folder
 * @param location file, folder or archive; {@code null} if the source could not be fetched
 * @param problem  why the source could not be fetched or resolved, or {@code null}
 */
public record ProcessModelSource(String label, Path location, String problem) {

    /**
     * Validates the components.
     *
     * @param label    name; not blank
     * @param location place; {@code null} only with a problem
     * @param problem  problem; blank becomes {@code null}
     */
    public ProcessModelSource {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("a source of process models needs a label");
        }
        label = label.strip();
        problem = problem == null || problem.isBlank() ? null : problem.strip();
        if (location == null && problem == null) {
            throw new IllegalArgumentException("source " + label + " needs a location");
        }
    }

    /**
     * Creates a source that was found.
     *
     * @param label    name
     * @param location place
     */
    public ProcessModelSource(final String label, final Path location) {
        this(label, location, null);
    }
}
