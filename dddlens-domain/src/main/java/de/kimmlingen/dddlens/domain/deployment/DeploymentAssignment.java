package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Assigns the rendered resources of deliveries to the applications of the workspace. A workload belongs to the
 * application whose hints in the workspace name its image or chart; otherwise to the one whose entry of the catalogue
 * names its image or labels; otherwise to the one whose name its image, its name or its labels carry. The other
 * resources follow the workload they select or that refers to them; in a delivery of one application they belong to
 * it. A workload that fits no or several applications becomes a finding with a suggestion.
 *
 * @param applications the names of the applications of the workspace
 * @param hints        per application the images and charts that belong to it
 * @param catalog      the catalogue of the workspace
 */
public record DeploymentAssignment(List<String> applications, Map<String, DeploymentSettings.Hints> hints,
        Catalog catalog) {

    /**
     * Copies.
     *
     * @param applications {@code null} becomes empty
     * @param hints        {@code null} becomes empty
     * @param catalog      {@code null} becomes none
     */
    public DeploymentAssignment {
        applications = applications == null ? List.of() : List.copyOf(applications);
        hints = hints == null ? Map.of() : Map.copyOf(hints);
        catalog = catalog == null ? Catalog.NONE : catalog;
    }

    /**
     * Whether a definition may deliver an application of the workspace, before anything is rendered: its name or the
     * path of its chart carries the name of an application, an application names the chart, or the catalogue names
     * the definition.
     *
     * @param definition the definition
     * @return {@code true} if it is worth fetching and rendering
     */
    public boolean candidate(final DeliveryDefinition definition) {
        for (final String application : applications) {
            if (contains(definition.name(), application) || definition.charts().stream()
                .anyMatch(chart -> contains(last(chart.path()), application) || chartHinted(application, chart.path()))
                || catalogNames(application, definition.name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Assigns the resources of deliveries.
     *
     * @param deliveries the deliveries
     * @return the deliveries with their applications and the findings
     */
    public Result assign(final List<Delivery> deliveries) {
        final List<Delivery> assigned = new ArrayList<>();
        final List<SystemFinding> findings = new ArrayList<>();
        for (final Delivery delivery : deliveries) {
            assigned.add(assign(delivery, findings));
        }
        return new Result(assigned, findings);
    }

    private Delivery assign(final Delivery delivery, final List<SystemFinding> findings) {
        final List<Resource> resources = new ArrayList<>();
        final Set<String> owners = new TreeSet<>();
        for (final Resource resource : delivery.resources()) {
            if (resource.concept() instanceof ResourceConcept.Workload workload) {
                final Set<String> candidates = candidates(delivery, resource, workload);
                final String subject = delivery.environment() + " " + delivery.definition() + " " + resource.key();
                if (candidates.size() == 1) {
                    final String owner = candidates.iterator().next();
                    owners.add(owner);
                    resources.add(resource.assignedTo(owner));
                    continue;
                }
                if (candidates.isEmpty()) {
                    findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_UNASSIGNED, "", subject,
                        "The workload " + resource.key() + " belongs to no application of the workspace"
                            + suggestion(resource, workload)));
                } else {
                    findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_AMBIGUOUS, "", subject,
                        "The workload " + resource.key() + " fits the applications " + String.join(", ", candidates)
                            + "; name its image under applications[].deployment.images of the right one"));
                }
            }
            resources.add(resource);
        }
        if (owners.isEmpty()) {
            applications.stream().filter(application -> chartHinted(application, delivery.chart().path()))
                .forEach(owners::add);
        }
        final List<Resource> result = new ArrayList<>();
        for (final Resource resource : resources) {
            result.add(resource.application() != null ? resource
                : resource.assignedTo(follow(resource, resources, owners)));
        }
        return delivery.with(new ArrayList<>(owners), result);
    }

    /** The application a resource without image follows: the workload it selects or that refers to it. */
    private static String follow(final Resource resource, final List<Resource> resources, final Set<String> owners) {
        final Map<String, String> selector = selector(resource.concept());
        for (final Resource other : resources) {
            if (other.application() == null || !(other.concept() instanceof ResourceConcept.Workload workload)) {
                continue;
            }
            if (!selector.isEmpty() && workload.selectorLabels().entrySet().containsAll(selector.entrySet())
                || other.references().contains(resource.key()) || resource.references().contains(other.key())
                || other.name().equals(resource.name())) {
                return other.application();
            }
        }
        return owners.size() == 1 ? owners.iterator().next() : null;
    }

    private static Map<String, String> selector(final ResourceConcept concept) {
        return switch (concept) {
            case ResourceConcept.ServiceEndpoint service -> service.selector();
            case ResourceConcept.NetworkRule rule -> rule.selector();
            case ResourceConcept.CallPermission permission -> permission.selector();
            case null, default -> Map.of();
        };
    }

    private Set<String> candidates(final Delivery delivery, final Resource resource,
            final ResourceConcept.Workload workload) {
        final ImageRef image = workload.image();
        final Set<String> hinted = new LinkedHashSet<>();
        final Set<String> catalogued = new LinkedHashSet<>();
        final Set<String> named = new LinkedHashSet<>();
        for (final String application : applications) {
            final DeploymentSettings.Hints hint = hints.get(application);
            if (hint != null && (image != null && hint.images().stream().anyMatch(image::matches)
                || hint.images().isEmpty() && chartHinted(application, delivery.chart().path()))) {
                hinted.add(application);
            }
            final CatalogEntry entry = catalog.component(application).orElse(null);
            if (entry != null && (image != null && entry.assignment().images().stream().anyMatch(image::matches)
                || selects(entry.assignment().resourceSelector(), resource.labels())
                || entry.assignment().deliveryInstance().equals(delivery.definition()))) {
                catalogued.add(application);
            }
            if (image != null && image.matches(application) || resource.name().equalsIgnoreCase(application)
                || resource.labels().values().stream().anyMatch(application::equalsIgnoreCase)) {
                named.add(application);
            }
        }
        return !hinted.isEmpty() ? hinted : !catalogued.isEmpty() ? catalogued : named;
    }

    private String suggestion(final Resource resource, final ResourceConcept.Workload workload) {
        final String image = workload.image() == null ? resource.name() : workload.image().name();
        final String closest = applications.stream().filter(application -> contains(image, application)
            || contains(application, image)).findFirst().orElse(null);
        return closest == null ? "; name its image under applications[].deployment.images"
            : "; perhaps " + closest + ": name the image " + image + " under applications[].deployment.images";
    }

    private boolean chartHinted(final String application, final String chart) {
        final DeploymentSettings.Hints hint = hints.get(application);
        return hint != null && chart != null && hint.charts().stream().anyMatch(named -> named.equals(chart)
            || last(named).equals(last(chart)));
    }

    private boolean catalogNames(final String application, final String definition) {
        return catalog.component(application).map(entry -> entry.assignment().deliveryInstance().equals(definition))
            .orElse(false);
    }

    private static boolean selects(final String selector, final Map<String, String> labels) {
        if (selector.isBlank()) {
            return false;
        }
        for (final String part : selector.split(",")) {
            final String[] pair = part.split("=", 2);
            if (pair.length != 2 || !pair[1].strip().equals(labels.get(pair[0].strip()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean contains(final String text, final String name) {
        return normal(text).contains(normal(name));
    }

    private static String normal(final String text) {
        return Objects.requireNonNullElse(text, "").toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String last(final String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * The deliveries with their applications, and the findings about workloads without or with several.
     *
     * @param deliveries the deliveries
     * @param findings   the findings
     */
    public record Result(List<Delivery> deliveries, List<SystemFinding> findings) {

        /**
         * Copies.
         *
         * @param deliveries {@code null} becomes empty
         * @param findings   {@code null} becomes empty
         */
        public Result {
            deliveries = deliveries == null ? List.of() : List.copyOf(deliveries);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }
}
