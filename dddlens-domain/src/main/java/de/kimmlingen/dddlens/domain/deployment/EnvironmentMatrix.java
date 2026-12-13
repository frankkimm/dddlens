package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The environment matrix: one row per delivered application, one cell per environment in the order of the
 * environments, with charts, state, images and the number of resources. A cell differs when its charts or images are
 * not those of the environment before it in which the application is delivered. The rows are grouped by the product
 * system the catalogue names for the application, those without system last, and sorted by name within a group.
 *
 * @param environments the environments, in order
 * @param rows         the rows, grouped and sorted
 */
public record EnvironmentMatrix(List<Environment> environments, List<Row> rows) {

    /**
     * Copies.
     *
     * @param environments {@code null} becomes empty
     * @param rows         {@code null} becomes empty
     */
    public EnvironmentMatrix {
        environments = environments == null ? List.of() : List.copyOf(environments);
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    /**
     * Builds the matrix of the deliveries.
     *
     * @param model   the deliveries
     * @param catalog the catalogue that names the product systems and components
     * @return the matrix
     */
    public static EnvironmentMatrix of(final DeploymentModel model, final Catalog catalog) {
        final Catalog entries = catalog == null ? Catalog.NONE : catalog;
        final List<Row> rows = new ArrayList<>();
        model.placements().stream().map(DeploymentModel.Placement::application).distinct().forEach(application -> {
            final List<Cell> cells = new ArrayList<>();
            Cell before = null;
            for (final Environment environment : model.environments()) {
                final Cell cell = cell(model, environment.id(), application, before);
                cells.add(cell);
                before = cell == null ? before : cell;
            }
            final CatalogEntry component = entries.component(application).orElse(null);
            rows.add(new Row(application, component == null ? null : component.name(), component == null ? null
                : component.system(), cells));
        });
        rows.sort(Comparator.comparing((Row row) -> row.system() == null).thenComparing(row -> Objects.toString(
            row.system(), "")).thenComparing(Row::application));
        return new EnvironmentMatrix(model.environments(), rows);
    }

    /**
     * The product systems of the rows, in order, without repetition.
     *
     * @return the systems; {@code null} stands for the rows without system
     */
    public List<String> systems() {
        final List<String> result = new ArrayList<>();
        rows.forEach(row -> {
            if (!result.contains(row.system())) {
                result.add(row.system());
            }
        });
        return result;
    }

    private static Cell cell(final DeploymentModel model, final String environment, final String application,
            final Cell before) {
        final List<Delivery> deliveries = model.deliveries(environment, application);
        if (deliveries.isEmpty()) {
            return null;
        }
        final List<Resource> resources = deliveries.stream().flatMap(delivery -> delivery.resources().stream())
            .filter(resource -> application.equals(resource.application())).toList();
        final List<String> charts = deliveries.stream().map(delivery -> (delivery.chart().name() + " "
            + delivery.chart().version()).strip()).toList();
        final List<String> images = resources.stream().map(Resource::concept)
            .filter(ResourceConcept.Workload.class::isInstance)
            .map(concept -> ((ResourceConcept.Workload) concept).image()).filter(Objects::nonNull)
            .map(ImageRef::nameWithState).distinct().sorted().toList();
        final Delivery.Rendering rendering = deliveries.stream().map(Delivery::rendering)
            .filter(state -> state != Delivery.Rendering.RENDERED).findFirst().orElse(Delivery.Rendering.RENDERED);
        final Delivery first = deliveries.getFirst();
        return new Cell(environment, charts, first.chart().ref(), first.chart().commit(), images, rendering,
            resources.size(), before != null && (!before.charts().equals(charts) || !before.images().equals(images)));
    }

    /**
     * A row of the matrix.
     *
     * @param application the application
     * @param component   the name of its component in the catalogue; {@code null} if none
     * @param system      the product system; {@code null} if the catalogue names none
     * @param cells       one cell per environment; {@code null} where it is not delivered
     */
    public record Row(String application, String component, String system, List<Cell> cells) {

        /**
         * Validates and copies; the cells may hold {@code null}.
         *
         * @param application not {@code null}
         * @param component   component or {@code null}
         * @param system      system or {@code null}
         * @param cells       {@code null} becomes empty
         */
        public Row {
            Objects.requireNonNull(application, "application");
            cells = cells == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(cells));
        }
    }

    /**
     * What is delivered of an application in an environment.
     *
     * @param environment the environment
     * @param charts      the charts with version
     * @param ref         the state of the first chart
     * @param commit      the commit of that state, or {@code null}
     * @param images      the images with their state
     * @param rendering   whether all deliveries were rendered
     * @param resources   the number of resources of the application
     * @param differs     whether charts or images differ from the environment before
     */
    public record Cell(String environment, List<String> charts, String ref, String commit, List<String> images,
            Delivery.Rendering rendering, int resources, boolean differs) {

        /**
         * Copies.
         *
         * @param environment the environment
         * @param charts      {@code null} becomes empty
         * @param ref         the state
         * @param commit      the commit or {@code null}
         * @param images      {@code null} becomes empty
         * @param rendering   the rendering
         * @param resources   the number of resources
         * @param differs     whether it differs
         */
        public Cell {
            charts = charts == null ? List.of() : List.copyOf(charts);
            images = images == null ? List.of() : List.copyOf(images);
        }
    }
}
