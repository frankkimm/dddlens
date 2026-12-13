package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentMatrix;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The processes in the environments: one row per process of a delivered application, one cell per environment with
 * what is delivered of the application there, as in the environment matrix. A process is delivered with the
 * application whose models hold it, so the cells show in which version it runs where; a cell differs when charts or
 * images are not those of the environment before it.
 *
 * @param environments the environments, in order
 * @param rows         the rows in the order of the matrix, the processes of an application by key
 */
public record ProcessEnvironments(List<Environment> environments, List<Row> rows) {

    /**
     * Copies.
     *
     * @param environments {@code null} becomes empty
     * @param rows         {@code null} becomes empty
     */
    public ProcessEnvironments {
        environments = environments == null ? List.of() : List.copyOf(environments);
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    /**
     * Builds the rows of the processes of the delivered applications.
     *
     * @param model     the deliveries
     * @param catalog   the catalogue that orders the applications as the matrix does
     * @param processes the processes of the system
     * @return the processes in the environments; without rows if no application with processes is delivered
     */
    public static ProcessEnvironments of(final DeploymentModel model, final Catalog catalog,
            final List<ProcessLink> processes) {
        final EnvironmentMatrix matrix = EnvironmentMatrix.of(model, catalog);
        final List<Row> rows = new ArrayList<>();
        for (final EnvironmentMatrix.Row matrixRow : matrix.rows()) {
            processes(processes, matrixRow.application()).forEach((key, name) -> rows.add(new Row(
                matrixRow.application(), key, name, matrixRow.cells())));
        }
        return new ProcessEnvironments(matrix.environments(), rows);
    }

    /**
     * The processes of an application, by key in their order, each with its name.
     *
     * @param processes   the processes of the system
     * @param application the application whose models hold them
     * @return per key the name; empty without processes
     */
    public static Map<String, String> processes(final List<ProcessLink> processes, final String application) {
        final Map<String, String> result = new LinkedHashMap<>();
        if (processes != null) {
            processes.stream().filter(link -> link.application().equals(application)).sorted()
                .forEach(link -> result.put(link.process(), link.name()));
        }
        return result;
    }

    /**
     * A process with the cells of its application.
     *
     * @param application the application whose models hold the process
     * @param process     key of the process
     * @param name        name for people
     * @param cells       one cell per environment; {@code null} where the application is not delivered
     */
    public record Row(String application, String process, String name, List<EnvironmentMatrix.Cell> cells) {

        /**
         * Validates and copies; the cells may hold {@code null}.
         *
         * @param application not {@code null}
         * @param process     not {@code null}
         * @param name        {@code null} becomes the key
         * @param cells       {@code null} becomes empty
         */
        public Row {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(process, "process");
            name = name == null || name.isBlank() ? process : name;
            cells = cells == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(cells));
        }

        /**
         * Tells whether the application is delivered in different versions: whether any cell differs from the
         * environment before it.
         *
         * @return {@code true} if the versions differ
         */
        public boolean differs() {
            return cells.stream().anyMatch(cell -> cell != null && cell.differs());
        }
    }
}
