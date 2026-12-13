package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.api.ApiPaths;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.Reachability;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The section „Operations“ of the architecture page of an application: in which environments it is delivered, with
 * chart, state and a link to the tree of resources, and its workloads with image, replicas, limits and probes. It is
 * built from the system, as the deliveries are read for the workspace, and placed before the findings.
 */
public final class DeploymentSections {

    private DeploymentSections() {
    }

    /**
     * Adds the section to the page of an application when the application is delivered.
     *
     * @param page        the page of the application
     * @param system      the system with its deliveries
     * @param application the name of the application
     * @param sections    the sections to write
     * @return the page with the section; the same page without deliveries or when the section is not chosen
     */
    public static Page withDeployment(final Page page, final SystemModel system, final String application,
            final Set<SectionId> sections) {
        Objects.requireNonNull(page, "page");
        if (system == null) {
            return page;
        }
        final List<Section> added = new ArrayList<>();
        if (sections == null || sections.contains(SectionId.DEPLOYMENT)) {
            application(system.deployment(), application, offered(page)).ifPresent(added::add);
        }
        if (sections == null || sections.contains(SectionId.ENVIRONMENT_PROPERTIES)) {
            properties(system.deployment(), application).ifPresent(added::add);
        }
        if (added.isEmpty()) {
            return page;
        }
        final List<Section> result = new ArrayList<>(page.sections());
        int index = result.size();
        for (int i = 0; i < result.size(); i++) {
            if (result.get(i).id() == SectionId.FINDINGS) {
                index = i;
            }
        }
        result.addAll(index, added);
        return new Page(page.id(), page.title(), page.header(), result);
    }

    /**
     * Builds the section of the properties of an application per environment: value, how it reaches the property,
     * the line of the file of values that wins and the channels the property names. Values of secrets are never
     * shown.
     *
     * @param model       the deliveries with the values of the properties
     * @param application the name of the application
     * @return the section, empty when the application reads no property where it is delivered
     */
    static Optional<Section> properties(final DeploymentModel model, final String application) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final PropertyValues property : model.properties()) {
            if (!property.application().equals(application)) {
                continue;
            }
            for (final PropertyValues.EnvironmentValue value : property.values()) {
                final Cell shown = switch (value.source()) {
                    case SECRET -> Cell.of(TextKey.PROPERTY_SECRET_VALUE);
                    case NONE -> Cell.of(TextKey.PROPERTY_WITHOUT_VALUE);
                    default -> Cell.code(value.value() == null ? "" : value.value());
                };
                final String placeLink = placeLink(value.place());
                // the origin leads to where the value is set: the entry of the template, the line of the
                // configuration file or the place in the code with its default
                final Cell origin = switch (value.source()) {
                    case VARIABLE, CONFIGURATION, SECRET -> linked(Cell.of(TextKey.PROPERTY_FROM_VARIABLE,
                        value.variable(), value.holder().isEmpty() ? "" : "(" + value.holder() + ")"),
                        value.entries().isEmpty() ? null : link(value.entries().getFirst()));
                    case FILE -> value.place().isEmpty() ? Cell.of(TextKey.PROPERTY_FROM_PROFILE, value.profile())
                        : linked(Cell.of(TextKey.PROPERTY_FROM_FILE, value.profile(), value.place()), placeLink);
                    case DEFAULT -> linked(Cell.of(TextKey.PROPERTY_FROM_CODE_DEFAULT), property.readers().isEmpty()
                        ? null : readerLink(property.readers().getFirst()));
                    case NONE -> Cell.of("");
                };
                final Cell configuration = value.place().isEmpty() ? Cell.of("")
                    : linked(Cell.code(value.place()), placeLink);
                final Cell file = value.origins().isEmpty() ? Cell.of("") : origin(value.origins()
                    .getLast());
                rows.add(List.of(Cell.code(property.key()), Cell.of(value.environment())
                    .linked(treeLink(value.environment(), application)), shown, origin, configuration, file,
                    linked(Cell.of(readBy(property)), property.readers().isEmpty() ? null
                        : readerLink(property.readers().getFirst()))));
            }
        }
        return Block.Table.of(List.of(Text.of(TextKey.COL_PROPERTY), Text.of(TextKey.COL_ENVIRONMENT),
            Text.of(TextKey.COL_VALUE), Text.of(TextKey.COL_ORIGIN), Text.of(TextKey.COL_CONFIGURATION_FILE),
            Text.of(TextKey.COL_FILE), Text.of(TextKey.COL_READ_BY)), rows).flatMap(table -> Section.of(
                SectionId.ENVIRONMENT_PROPERTIES, List.of(table), List.of()));
    }

    private static Cell linked(final Cell cell, final String link) {
        return link == null ? cell : cell.linked(link);
    }

    /**
     * The link of a place in the configuration files of the application, {@code <path>:<line>}, into the sources of
     * the application; none if only the name of the file is known.
     *
     * @param place the place
     * @return the link, or {@code null}
     */
    static String placeLink(final String place) {
        final int colon = place.lastIndexOf(':');
        if (colon < 1 || !place.substring(0, colon).contains("/")) {
            return null;
        }
        try {
            return SourceRef.file(place.substring(0, colon), Integer.parseInt(place.substring(colon + 1))).link();
        } catch (final NumberFormatException e) {
            return SourceRef.file(place, 0).link();
        }
    }

    /**
     * The link of a place in the code that reads a property, {@code <class>#<member>}, into the file of its class.
     *
     * @param reader the place
     * @return the link
     */
    static String readerLink(final String reader) {
        final int hash = reader.indexOf('#');
        return SourceRef.type(hash < 0 ? reader : reader.substring(0, hash), 0).link();
    }

    private static String link(final SourceLocation place) {
        return SourceRef.file(place.repository(), place.commit() == null ? place.ref() : place.commit(),
            place.path(), place.line(), null).link();
    }

    /**
     * Who reads a property: the channels it names and the places in the code, as class and member, e.g.
     * {@code OrderClient.timeout}.
     */
    private static String readBy(final PropertyValues property) {
        final List<String> all = new ArrayList<>(property.channels());
        property.readers().forEach(reader -> all.add(readerLabel(reader)));
        return String.join(", ", all);
    }

    /**
     * The short form of a place in the code that reads a property: the simple name of the class and the member.
     *
     * @param reader the place, {@code <class>#<member>}
     * @return e.g. {@code OrderClient.timeout}
     */
    public static String readerLabel(final String reader) {
        final int hash = reader.indexOf('#');
        final String type = hash < 0 ? reader : reader.substring(0, hash);
        final String simple = type.substring(type.lastIndexOf('.') + 1).replace('$', '.');
        return hash < 0 ? simple : simple + "." + reader.substring(hash + 1);
    }

    private static Cell origin(final SourceLocation place) {
        return Cell.code(place.path() + ":" + place.line()).linked(link(place));
    }

    /**
     * Builds the section of an application.
     *
     * @param model       the deliveries
     * @param application the name of the application
     * @return the section, empty when the application is not delivered
     */
    static Optional<Section> application(final DeploymentModel model, final String application) {
        return application(model, application, Map.of());
    }

    /**
     * Builds the section of an application whose reached operations link to the offered interfaces on the same page.
     *
     * @param model       the deliveries
     * @param application the name of the application
     * @param offered     the anchors of the offered interfaces of the page by their operations, {@code METHOD /path}
     * @return the section, empty when the application is not delivered
     */
    static Optional<Section> application(final DeploymentModel model, final String application,
            final Map<String, String> offered) {
        final List<List<Cell>> environments = new ArrayList<>();
        final List<List<Cell>> workloads = new ArrayList<>();
        for (final DeploymentModel.Placement placement : model.placements()) {
            if (!placement.application().equals(application)) {
                continue;
            }
            final List<Delivery> deliveries = model.deliveries(placement.environment(), application);
            final List<Resource> resources = deliveries.stream().flatMap(delivery -> delivery.resources().stream())
                .filter(resource -> application.equals(resource.application())).toList();
            final String charts = deliveries.stream().map(delivery -> delivery.chart().name() + " "
                + delivery.chart().version() + " (" + delivery.chart().ref() + (delivery.chart().commit() == null
                    ? "" : " " + shortCommit(delivery.chart().commit())) + ")").collect(Collectors.joining(", "));
            final boolean rendered = deliveries.stream()
                .allMatch(delivery -> delivery.rendering() == Delivery.Rendering.RENDERED);
            final Cell chartCell = deliveries.size() == 1 ? Cell.of(charts).linked(source(deliveries.get(0),
                "Chart.yaml", 0)) : Cell.of(charts);
            environments.add(List.of(Cell.of(placement.environment())
                .linked(treeLink(placement.environment(), application)),
                Cell.code(deliveries.get(0).namespace()), chartCell, rendered
                    ? Cell.of(String.valueOf(resources.size())) : Cell.of(TextKey.DEPLOYMENT_NOT_RENDERED)));
            for (final Delivery delivery : deliveries) {
                for (final Resource resource : delivery.resources()) {
                    if (application.equals(resource.application())
                        && resource.concept() instanceof ResourceConcept.Workload workload) {
                        final Cell name = Cell.code(resource.kind() + "/" + resource.name());
                        workloads.add(List.of(Cell.of(placement.environment()), resource.template() == null ? name
                            : name.linked(source(delivery, resource.template(), resource.line())),
                            Cell.code(workload.image() == null ? "" : workload.image().nameWithState()),
                            Cell.of(workload.replicas() == null ? "" : String.valueOf(workload.replicas())),
                            Cell.of(text(workload.limits())), Cell.of(workload.probes().stream()
                                .map(ResourceConcept.Probe::kind).collect(Collectors.joining(", ")))));
                    }
                }
            }
        }
        final List<Block> blocks = new ArrayList<>();
        Block.Table.of(List.of(Text.of(TextKey.COL_ENVIRONMENT), Text.of(TextKey.COL_NAMESPACE),
            Text.of(TextKey.COL_CHART), Text.of(TextKey.COL_RESOURCES)), environments).ifPresent(blocks::add);
        Block.Table.of(List.of(Text.of(TextKey.COL_ENVIRONMENT), Text.of(TextKey.COL_WORKLOAD),
            Text.of(TextKey.COL_IMAGES), Text.of(TextKey.COL_REPLICAS), Text.of(TextKey.COL_LIMITS),
            Text.of(TextKey.COL_PROBES)), workloads).ifPresent(blocks::add);
        // the paths from outside: access, hosts and path of the rule with the operations they reach
        final List<List<Cell>> reached = new ArrayList<>();
        for (final Reachability.Reach reach : model.reachability()) {
            if (reach.application().equals(application)) {
                reached.add(List.of(Cell.of(reach.environment()).linked(treeLink(reach.environment(), application)),
                    Cell.code(reach.access()), Cell.of(String.join(", ", reach.hosts())), Cell.code(reach.path()),
                    reach.operations().isEmpty() ? Cell.of(TextKey.REACH_NO_OPERATION)
                        : linkedOperations(reach.operations(), offered), reach.management()
                            ? Cell.of(TextKey.REACH_MANAGEMENT) : Cell.of("")));
            }
        }
        Block.Table.of(List.of(Text.of(TextKey.COL_ENVIRONMENT), Text.of(TextKey.COL_ACCESS),
            Text.of(TextKey.COL_HOSTS), Text.of(TextKey.COL_PATH), Text.of(TextKey.COL_OPERATIONS),
            Text.of(TextKey.COL_MANAGEMENT)), reached).ifPresent(blocks::add);
        return Section.of(SectionId.DEPLOYMENT, blocks, List.of());
    }

    /**
     * The operations reached by an access, linked to the section of the offered interface that has them. The path of
     * an access and of an operation in the code are compared leniently (see {@link ApiPaths#sameOperation}); when the
     * operations belong to several interfaces, the link leads to the first one.
     */
    private static Cell linkedOperations(final List<String> operations, final Map<String, String> offered) {
        final Cell cell = Cell.code(String.join(", ", operations));
        return operations.stream().flatMap(operation -> offered.entrySet().stream()
            .filter(entry -> ApiPaths.sameOperation(operation, entry.getKey())).map(Map.Entry::getValue))
            .findFirst().map(anchor -> cell.linked("#" + anchor)).orElse(cell);
    }

    /**
     * The anchors of the offered interfaces on a page by their operations, read from the tables of the section of the
     * interfaces: operation, method and path.
     */
    private static Map<String, String> offered(final Page page) {
        final Map<String, String> anchors = new LinkedHashMap<>();
        page.sections().stream().filter(section -> section.id() == SectionId.INTERFACES)
            .flatMap(section -> section.subsections().stream())
            .filter(sub -> sub.title() != null && sub.title().key() == TextKey.SUB_OFFERED)
            .forEach(sub -> sub.blocks().stream().filter(Block.Table.class::isInstance).map(Block.Table.class::cast)
                .flatMap(table -> table.rows().stream()).filter(row -> row.size() >= 3)
                .forEach(row -> {
                    final String method = row.get(1).text() == null ? null : row.get(1).text().literal();
                    final String path = row.get(2).text() == null ? null : row.get(2).text().literal();
                    if (method != null && !method.isBlank() && path != null && !path.isBlank()) {
                        anchors.putIfAbsent(method + " " + path, sub.anchor());
                    }
                }));
        return anchors;
    }

    /**
     * The link to the tree of resources of an application in an environment, a diagram of the system. Other pages
     * that name a delivery, e.g. the processes of an application, link to it the same way; {@code PageLinks} resolves it.
     *
     * @param environment the environment
     * @param application the application
     * @return the link of the cell
     */
    public static String treeLink(final String environment, final String application) {
        return "diagram:SYSTEM:" + ResourceTreeDrawing.id(environment, application);
    }

    /**
     * The link to a file of the chart of a delivery at the fetched state: the commit, or the ref without one.
     *
     * @param delivery the delivery
     * @param file     path of the file inside the chart
     * @param line     line from 1; 0 for the whole file
     * @return the link of the cell
     */
    static String source(final Delivery delivery, final String file, final int line) {
        final Delivery.ChartSource chart = delivery.chart();
        final String state = chart.commit() == null || chart.commit().isEmpty() ? chart.ref() : chart.commit();
        final String path = chart.path() == null || chart.path().isEmpty() ? file : chart.path() + "/" + file;
        return SourceRef.file(chart.repository(), state, path, line, null).link();
    }

    private static String shortCommit(final String commit) {
        return commit.length() > 8 ? commit.substring(0, 8) : commit;
    }

    private static String text(final Map<String, String> values) {
        return values == null ? "" : values.entrySet().stream().sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + " " + entry.getValue())
            .collect(Collectors.joining(", "));
    }
}
