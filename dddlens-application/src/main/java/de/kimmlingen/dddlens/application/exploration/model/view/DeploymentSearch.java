package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.export.ExportedDeployment;
import de.kimmlingen.dddlens.domain.system.ProcessEnvironments;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The searchable elements of the operations: environments, definitions, resources, charts, files of values, the
 * processes in the environments they are delivered in and the entries of the software catalogue.
 */
final class DeploymentSearch {

    private DeploymentSearch() {
    }

    /**
     * Lists the elements that the search finds.
     *
     * @param deployment the deliveries and the catalogue of the last run
     * @param processes  the processes of the system, found also in the environments they are delivered in
     * @param notes      receives what a hit shows next to its name where the kind alone does not tell it: the kind
     *                   of Kubernetes of a resource
     * @return the references in the order of the model
     */
    static List<ElementRef> refs(final ExportedDeployment deployment, final List<ProcessLink> processes,
            final BiConsumer<ElementRef, String> notes) {
        final List<ElementRef> refs = new ArrayList<>();
        final DeploymentModel model = deployment.model();
        for (final Environment environment : model.environments()) {
            refs.add(new ElementRef(ElementRef.Kind.ENVIRONMENT, null, environment.id(), environment.id()));
        }
        for (final DeliveryDefinition definition : model.definitions()) {
            final String application = model.deliveries().stream()
                .filter(delivery -> delivery.definition().equals(definition.name()))
                .flatMap(delivery -> delivery.applications().stream()).findFirst().orElse(null);
            refs.add(new ElementRef(ElementRef.Kind.DELIVERY, application, definition.name(), definition.name()));
        }
        for (final Delivery delivery : model.deliveries()) {
            final String environment = delivery.environment();
            final String application = delivery.applications().isEmpty() ? null : delivery.applications().getFirst();
            if (application == null) {
                continue;
            }
            refs.add(new ElementRef(ElementRef.Kind.CHART, application, environment, chartName(delivery.chart())
                + " · " + environment));
            ProcessEnvironments.processes(processes, application).values().forEach(name -> refs.add(
                new ElementRef(ElementRef.Kind.PROCESS_DELIVERY, application, environment, name + " · "
                    + environment)));
            delivery.values().forEach(values -> refs.add(new ElementRef(ElementRef.Kind.VALUES_FILE, application,
                environment + "/" + values.path(), values.path() + " · " + environment)));
            for (final Resource resource : delivery.resources()) {
                final ElementRef ref = new ElementRef(ElementRef.Kind.RESOURCE, resource.application() == null
                    ? application : resource.application(), environment + "/" + resource.namespace() + "/"
                    + resource.key(), resource.kind() + " " + resource.name() + " · " + environment);
                refs.add(ref);
                notes.accept(ref, resource.kind());
            }
        }
        // the keys of the configuration, once per application, with the places in the code that read them
        model.properties().stream().filter(property -> property.application() != null)
            .map(property -> new ElementRef(ElementRef.Kind.PROPERTY, property.application(), property.key(),
                property.key())).distinct().forEach(refs::add);
        final Catalog catalog = deployment.catalog();
        for (final CatalogEntry entry : catalog.entries()) {
            final String label = entry.title() == null || entry.title().isBlank() ? entry.name() : entry.title();
            switch (entry.kind()) {
                case COMPONENT -> refs.add(new ElementRef(ElementRef.Kind.CATALOG_ENTRY, catalog.applications()
                    .entrySet().stream().filter(assigned -> assigned.getValue().equals(entry.name()))
                    .map(Map.Entry::getKey).findFirst().orElse(null), entry.name(), label));
                case PRODUCT_SYSTEM -> refs.add(new ElementRef(ElementRef.Kind.PRODUCT_SYSTEM, null, entry.name(),
                    label));
                case BUSINESS_AREA -> refs.add(new ElementRef(ElementRef.Kind.BUSINESS_AREA, null, entry.name(),
                    label));
                case API -> refs.add(new ElementRef(ElementRef.Kind.CATALOG_API, null, entry.name(), label));
                case LOCATION -> {
                    // a reference to further files is no element of its own
                }
            }
        }
        return refs;
    }

    /**
     * The name of a chart in the search: name and version as the chart names them; without a name, as for plain
     * manifests or a chart not read, its folder in the repository, else the repository.
     *
     * @param chart the chart of a delivery
     * @return the name, never blank
     */
    static String chartName(final Delivery.ChartSource chart) {
        if (!chart.name().isBlank()) {
            return (chart.name() + " " + chart.version()).strip();
        }
        final String path = chart.path() == null ? "" : chart.path().replace('\\', '/').replaceAll("/+$", "");
        return path.isBlank() || ".".equals(path) ? chart.repository() : path;
    }
}
