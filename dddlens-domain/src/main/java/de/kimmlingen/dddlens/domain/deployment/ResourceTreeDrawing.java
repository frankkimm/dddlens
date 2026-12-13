package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What the tree of resources of an application in an environment shows, the same in every output: on the left the
 * sources – each definition, its chart and its files of values in the order they apply; on the right a frame per
 * namespace with the resources in rows by group, each as a card with icon, kind, name, up to two lines and the marks
 * of its findings; and the edges between them.
 *
 * @param environment the environment
 * @param application the application
 * @param sources     the cards of the sources, per definition: definition, chart, values
 * @param frames      the frames of the namespaces
 * @param edges       the edges, from source to target by the identifiers of the cards
 */
public record ResourceTreeDrawing(String environment, String application, List<Card> sources, List<Frame> frames,
        List<Edge> edges) {

    /** Most lines a card shows below its name. */
    public static final int LINES = 2;

    /** Kind of the card of a process the delivery contains. */
    public static final String PROCESS_KIND = "Process";

    /** Start of the identifier of the card of a process, followed by its key. */
    public static final String PROCESS_PREFIX = "process:";

    /**
     * Validates and copies.
     *
     * @param environment not blank
     * @param application not blank
     * @param sources     {@code null} becomes empty
     * @param frames      {@code null} becomes empty
     * @param edges       {@code null} becomes empty
     */
    public ResourceTreeDrawing {
        if (environment == null || environment.isBlank() || application == null || application.isBlank()) {
            throw new IllegalArgumentException("a tree of resources needs an environment and an application");
        }
        sources = sources == null ? List.of() : List.copyOf(sources);
        frames = frames == null ? List.of() : List.copyOf(frames);
        edges = edges == null ? List.of() : List.copyOf(edges);
    }

    /**
     * Returns the identifier of the drawing, as diagrams and pages name it.
     *
     * @return {@code deployment-<environment>-<application>}
     */
    public String id() {
        return id(environment, application);
    }

    /**
     * Returns the identifier of the drawing of an application in an environment.
     *
     * @param environment the environment
     * @param application the application
     * @return {@code deployment-<environment>-<application>}
     */
    public static String id(final String environment, final String application) {
        return "deployment-" + environment + "-" + application;
    }

    /**
     * Tells whether the drawing shows nothing.
     *
     * @return {@code true} without sources and frames
     */
    public boolean isEmpty() {
        return sources.isEmpty() && frames.isEmpty();
    }

    /**
     * Draws the tree of an application in an environment.
     *
     * @param model       the deliveries of the workspace
     * @param environment the environment
     * @param application the application
     * @param findings    the findings of the system, of which those about the cards are marked
     * @return the drawing; empty if the application is not delivered there
     */
    public static ResourceTreeDrawing of(final DeploymentModel model, final String environment,
            final String application, final List<SystemFinding> findings) {
        return of(model, environment, application, findings, Map.of());
    }

    /**
     * Builds the drawing of an application in an environment with the processes the delivery contains: one card per
     * process after the sources, linked to the process.
     *
     * @param model       the deliveries of the workspace
     * @param environment the environment
     * @param application the application
     * @param findings    the findings of the system, of which those about the cards are marked
     * @param processes   per key the name of each process of the application, in their order; empty for none
     * @return the drawing; empty if the application is not delivered there
     */
    public static ResourceTreeDrawing of(final DeploymentModel model, final String environment,
            final String application, final List<SystemFinding> findings, final Map<String, String> processes) {
        final List<Card> sources = new ArrayList<>();
        final Map<String, List<Resource>> byNamespace = new LinkedHashMap<>();
        final List<Edge> edges = new ArrayList<>();
        final Map<String, Delivery> owners = new LinkedHashMap<>();
        for (final Delivery delivery : model.deliveries(environment, application)) {
            final String definitionId = "definition:" + delivery.definition();
            if (sources.stream().noneMatch(card -> card.id().equals(definitionId))) {
                sources.add(definition(model, delivery, findings));
            }
            final String chartId = "chart:" + delivery.definition() + ":" + delivery.chart().path();
            sources.add(chart(delivery, chartId, findings));
            edges.add(new Edge(definitionId, chartId, ""));
            int order = 0;
            for (final Delivery.ValuesSource values : delivery.values()) {
                final String valuesId = "values:" + delivery.definition() + ":" + (++order);
                sources.add(new Card(valuesId, "Values", values.path(), List.of(order + ". " + ref(values.ref())
                    + (values.exists() ? "" : " – missing")), marks(findings, values.path()), Target.source(
                        new SourceLocation(values.repository(), values.ref(), values.commit(), values.path(), 0))));
                edges.add(new Edge(valuesId, chartId, ""));
            }
            for (final Resource resource : delivery.resources()) {
                if (application.equals(resource.application()) || resource.application() == null
                    && delivery.applications().size() <= 1) {
                    byNamespace.computeIfAbsent(resource.namespace(), namespace -> new ArrayList<>()).add(resource);
                    owners.put(resource.namespace() + "/" + resource.key(), delivery);
                }
            }
            edges.add(new Edge(chartId, "namespace:" + delivery.namespace(), ""));
        }
        if (!sources.isEmpty()) {
            processes.forEach((key, name) -> sources.add(new Card(PROCESS_PREFIX + key, PROCESS_KIND, name,
                key.equals(name) ? List.of() : List.of(key), List.of(), new Target(Target.Kind.PROCESS, key, null))));
        }
        final List<Frame> frames = new ArrayList<>();
        byNamespace.forEach((namespace, resources) -> {
            final Map<ResourceGroup, List<Card>> rows = new LinkedHashMap<>();
            for (final ResourceGroup group : ResourceGroup.values()) {
                rows.put(group, new ArrayList<>());
            }
            resources.stream().sorted().forEach(resource -> rows.get(resource.group()).add(card(resource,
                owners.get(namespace + "/" + resource.key()), findings)));
            frames.add(new Frame(namespace, rows.entrySet().stream().filter(row -> !row.getValue().isEmpty())
                .map(row -> new Row(row.getKey(), row.getValue())).toList()));
            edges.addAll(between(namespace, resources));
        });
        return new ResourceTreeDrawing(environment, application, sources, frames, edges);
    }

    private static Card definition(final DeploymentModel model, final Delivery delivery,
            final List<SystemFinding> findings) {
        final DeliveryDefinition definition = model.definitions().stream().filter(candidate -> candidate.name()
            .equals(delivery.definition())).findFirst().orElse(null);
        final List<String> lines = new ArrayList<>();
        if (definition != null && definition.parent() != null) {
            lines.add("from " + definition.parent());
        }
        if (definition != null && !definition.origin().file().isEmpty()) {
            lines.add(definition.origin().file() + (definition.origin().line() > 0 ? ":" + definition.origin()
                .line() : ""));
        }
        final Target target = definition == null || definition.origin().file().isEmpty() ? Target.NONE
            : Target.source(new SourceLocation(definition.origin().repository(), definition.origin().ref(), null,
                definition.origin().file(), definition.origin().line()));
        return new Card("definition:" + delivery.definition(), definition != null && definition.kind()
            == DeliveryDefinition.Kind.GENERATED ? "ApplicationSet" : "Application", delivery.definition(),
            limited(lines), marks(findings, delivery.definition()), target);
    }

    private static Card chart(final Delivery delivery, final String id, final List<SystemFinding> findings) {
        final Delivery.ChartSource chart = delivery.chart();
        final String name = chart.name().isEmpty() ? chart.path() : chart.name() + (chart.version().isEmpty() ? ""
            : " " + chart.version());
        final List<String> lines = new ArrayList<>();
        lines.add(chart.path() + " @ " + ref(chart.ref()) + (chart.commit().isEmpty() ? "" : " ("
            + chart.commit().substring(0, Math.min(8, chart.commit().length())) + ")"));
        if (delivery.rendering() != Delivery.Rendering.RENDERED) {
            lines.add(delivery.rendering() == Delivery.Rendering.NOT_RENDERED ? "not rendered"
                : "not in the workspace");
        }
        final List<String> missing = missingDependencies(findings, chart.path());
        if (!missing.isEmpty()) {
            lines.add("without " + String.join(", ", missing) + " (not in charts/)");
        }
        return new Card(id, "Chart", name, limited(lines), marks(findings, chart.path()), Target.source(
            new SourceLocation(chart.repository(), chart.ref(), chart.commit(), chart.path() + "/Chart.yaml", 0)));
    }

    private static Card card(final Resource resource, final Delivery delivery, final List<SystemFinding> findings) {
        final List<String> lines = resource.concept() == null ? List.of() : resource.concept().lines();
        final Target target;
        if (resource.template() != null && delivery != null) {
            target = Target.source(new SourceLocation(delivery.chart().repository(), delivery.chart().ref(),
                delivery.chart().commit(), delivery.chart().file(resource.template()), resource.line()));
        } else {
            target = Target.NONE;
        }
        final String subject = delivery == null ? "" : DeliveryCheck.subject(delivery, resource);
        return new Card(resource.namespace() + "/" + resource.key(), resource.kind(), resource.name(),
            limited(lines), marks(findings, subject), target);
    }

    /** Edges between resources: references and services to the workloads they select. */
    private static List<Edge> between(final String namespace, final List<Resource> resources) {
        final Set<String> keys = new LinkedHashSet<>();
        resources.forEach(resource -> keys.add(resource.key()));
        final List<Edge> edges = new ArrayList<>();
        for (final Resource resource : resources) {
            for (final String reference : resource.references()) {
                if (keys.contains(reference) && !reference.equals(resource.key())) {
                    edges.add(new Edge(namespace + "/" + resource.key(), namespace + "/" + reference, ""));
                }
            }
            if (resource.concept() instanceof ResourceConcept.ServiceEndpoint service && !service.selector()
                .isEmpty()) {
                resources.stream().filter(other -> other.concept() instanceof ResourceConcept.Workload workload
                    && workload.selectorLabels().entrySet().containsAll(service.selector().entrySet()))
                    .forEach(workload -> edges.add(new Edge(namespace + "/" + resource.key(), namespace + "/"
                        + workload.key(), "")));
            }
        }
        return edges.stream().distinct().toList();
    }

    private static List<String> marks(final List<SystemFinding> findings, final String subject) {
        if (findings == null || subject == null || subject.isEmpty()) {
            return List.of();
        }
        return findings.stream().filter(finding -> finding.subject().equals(subject) || finding.subject()
            .startsWith(subject + " (")).map(finding -> finding.category().label()).distinct().toList();
    }

    /** The dependencies of a chart left out of its rendering, as name and version, from the findings about it. */
    private static List<String> missingDependencies(final List<SystemFinding> findings, final String chart) {
        if (findings == null) {
            return List.of();
        }
        final String prefix = chart + " (";
        return findings.stream().filter(finding -> finding.category()
            == SystemFinding.Category.CHART_DEPENDENCY_MISSING && finding.subject().startsWith(prefix)
            && finding.subject().endsWith(")")).map(finding -> finding.subject().substring(prefix.length(),
                finding.subject().length() - 1)).distinct().toList();
    }

    private static List<String> limited(final List<String> lines) {
        return lines.size() <= LINES ? lines : lines.subList(0, LINES);
    }

    private static String ref(final String ref) {
        return ref == null || ref.isEmpty() ? "HEAD" : ref;
    }

    /**
     * A card: a definition, chart, file of values or resource.
     *
     * @param id       identifier inside the drawing
     * @param kind     kind, which also names the icon
     * @param name     name
     * @param lines    up to two lines below the name
     * @param findings the short names of the findings about it
     * @param target   what it links to
     */
    public record Card(String id, String kind, String name, List<String> lines, List<String> findings,
            Target target) {

        /**
         * Validates and copies.
         *
         * @param id       not blank
         * @param kind     not blank
         * @param name     {@code null} becomes empty
         * @param lines    {@code null} becomes empty
         * @param findings {@code null} becomes empty
         * @param target   {@code null} becomes {@link Target#NONE}
         */
        public Card {
            if (id == null || id.isBlank() || kind == null || kind.isBlank()) {
                throw new IllegalArgumentException("a card needs an identifier and a kind");
            }
            name = name == null ? "" : name;
            lines = lines == null ? List.of() : List.copyOf(lines);
            findings = findings == null ? List.of() : List.copyOf(findings);
            target = target == null ? Target.NONE : target;
        }
    }

    /**
     * The frame of a namespace.
     *
     * @param namespace the namespace
     * @param rows      the rows of the groups that have cards, in the order of the groups
     */
    public record Frame(String namespace, List<Row> rows) {

        /**
         * Validates and copies.
         *
         * @param namespace {@code null} becomes empty
         * @param rows      {@code null} becomes empty
         */
        public Frame {
            namespace = namespace == null ? "" : namespace;
            rows = rows == null ? List.of() : List.copyOf(rows);
        }
    }

    /**
     * A row of a frame.
     *
     * @param group the group
     * @param cards the cards in the order of the resources
     */
    public record Row(ResourceGroup group, List<Card> cards) {

        /**
         * Validates and copies.
         *
         * @param group not {@code null}
         * @param cards {@code null} becomes empty
         */
        public Row {
            Objects.requireNonNull(group, "group");
            cards = cards == null ? List.of() : List.copyOf(cards);
        }
    }

    /**
     * An edge.
     *
     * @param from  identifier of the card or {@code namespace:<name>} it starts at
     * @param to    identifier it ends at
     * @param label label; empty for none
     */
    public record Edge(String from, String to, String label) {
    }

    /**
     * What a card links to; each output turns it into a link through its page model.
     *
     * @param kind   kind of target
     * @param key    the application, operation, configuration or key of a process; empty for a place in the sources
     * @param source the place in the sources; {@code null} for the others
     */
    public record Target(Kind kind, String key, SourceLocation source) {

        /** No target. */
        public static final Target NONE = new Target(Kind.NONE, "", null);

        /**
         * Validates.
         *
         * @param kind   not {@code null}
         * @param key    {@code null} becomes empty
         * @param source required for {@link Kind#SOURCE}
         */
        public Target {
            Objects.requireNonNull(kind, "kind");
            key = key == null ? "" : key;
            if (kind == Kind.SOURCE && source == null) {
                throw new IllegalArgumentException("a target in the sources needs its place");
            }
        }

        /**
         * Links to a place in the sources.
         *
         * @param source the place
         * @return the target
         */
        public static Target source(final SourceLocation source) {
            return new Target(Kind.SOURCE, "", source);
        }

        /** Kinds of targets. */
        public enum Kind {

            /** Nothing to link to. */
            NONE,

            /** A place in the sources: template, file of values, definition. */
            SOURCE,

            /** The page of an application. */
            APPLICATION,

            /** A process of the application, named by its key. */
            PROCESS
        }
    }
}
