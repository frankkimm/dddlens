package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentComparison;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentGroups;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentMatrix;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.documentation.DeploymentSections;
import de.kimmlingen.dddlens.domain.export.ExportedDeployment;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.source.SourceLinks;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.ProcessEnvironments;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Assembles the views of the operations from the deliveries of the last run: the environment matrix, the tree of
 * resources of an application in an environment, one resource and the icons.
 */
final class DeploymentViews {

    /** The categories of findings about deliveries and catalogue. */
    private static final Set<SystemFinding.Category> CATEGORIES = java.util.EnumSet.range(
        SystemFinding.Category.DEPLOYMENT_NOT_RENDERED, SystemFinding.Category.CHART_DEPENDENCY_MISSING);

    private DeploymentViews() {
    }

    /**
     * Assembles a view.
     *
     * @param snapshot the open workspace
     * @param query    which view
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown tree or resource
     */
    static DeploymentView assemble(final WorkspaceSnapshot snapshot, final DeploymentQuery query) {
        final ExportedSystem system = snapshot.system();
        final ExportedDeployment deployment = system == null ? ExportedDeployment.NONE : system.deployment();
        final List<ExportedSystem.Finding> findings = system == null ? List.of() : system.findings().stream()
            .filter(DeploymentViews::aboutDeliveries).toList();
        return switch (query) {
            case DeploymentQuery.Overview ignored -> overview(deployment, findings, system == null ? List.of()
                : system.processLinks(), entity -> ViewAssemblyService.catalogSpecification(snapshot, entity));
            case DeploymentQuery.Tree q -> tree(deployment, q.environment(), q.application());
            case DeploymentQuery.Resource q -> resource(deployment, findings, q);
            case DeploymentQuery.Icons ignored -> new DeploymentView.Icons(icons(deployment.model()));
            case DeploymentQuery.Properties q -> properties(deployment.model(), findings, q.application());
            case DeploymentQuery.Reachability q -> reachability(deployment.model(), findings, q.application());
            case DeploymentQuery.Mesh q -> mesh(deployment.model(), findings);
            case DeploymentQuery.Comparison q -> comparison(deployment.model(), q);
            // a file of a copy needs access to the copies, which the assembly of the views holds
            case DeploymentQuery.Source q -> throw new DddlensException(DddlensException.UNKNOWN_REFERENCE,
                "Unknown file " + q.path() + " of " + q.repository());
        };
    }

    /**
     * Whether a finding of the system overview is about deliveries or the catalogue, which the operations view shows.
     *
     * @param finding the finding
     * @return {@code true} for a finding about deliveries or the catalogue
     */
    static boolean aboutDeliveries(final ExportedSystem.Finding finding) {
        return category(finding).map(CATEGORIES::contains).orElse(false);
    }

    private static Optional<SystemFinding.Category> category(final ExportedSystem.Finding finding) {
        try {
            return Optional.of(SystemFinding.Category.valueOf(finding.category().toUpperCase(Locale.ROOT)
                .replace('-', '_')));
        } catch (final IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static DeploymentView.Overview overview(final ExportedDeployment deployment,
            final List<ExportedSystem.Finding> findings, final List<ProcessLink> processLinks,
            final java.util.function.Function<String, ElementRef> specifications) {
        final DeploymentModel model = deployment.model();
        final List<DeploymentView.EnvironmentColumn> columns = model.environments().stream()
            .map(environment -> new DeploymentView.EnvironmentColumn(environment.id(), environment.namespace(),
                environment.cluster())).toList();
        final EnvironmentMatrix matrix = EnvironmentMatrix.of(model, deployment.catalog());
        final List<DeploymentView.MatrixRow> rows = matrix.rows().stream().map(row -> new DeploymentView.MatrixRow(
            ElementRef.application(row.application()), row.component(), row.system(), cells(row.cells(), findings,
                row.application()))).toList();
        final List<DeploymentView.ProcessRow> processes = ProcessEnvironments.of(model, deployment.catalog(),
            processLinks).rows().stream().map(row -> new DeploymentView.ProcessRow(new ElementRef(
                ElementRef.Kind.PROCESS, row.application(), row.process(), row.name()),
                ElementRef.application(row.application()), cells(row.cells(), findings, row.application()),
                row.differs())).toList();
        final List<DeploymentView.DefinitionRow> definitions = model.definitions().stream()
            .map(definition -> new DeploymentView.DefinitionRow(definition.name(), definition.kind().name(),
                definition.parent(), definition.origin() == null ? null : definition.origin().file() + ":"
                    + definition.origin().line(), definition.origin() == null ? null : link(new SourceLocation(
                        definition.origin().repository(), definition.origin().ref(), null, definition.origin()
                            .file(), definition.origin().line())))).toList();
        final EnvironmentGroups layout = EnvironmentGroups.of(model);
        return new DeploymentView.Overview(columns, rows, processes, definitions, catalog(deployment.catalog(),
            specifications),
            findings.stream().map(DeploymentViews::finding).toList(), new DeploymentView.EnvironmentLayout(
                layout.rotated(), EnvironmentGroups.THRESHOLD, layout.basis().name(), layout.groups().stream()
                    .map(group -> new DeploymentView.EnvironmentGroup(group.name(), group.environments())).toList()));
    }

    /** The cells of an application in the environments, with the number of findings about each. */
    private static List<DeploymentView.MatrixCell> cells(final List<EnvironmentMatrix.Cell> cells,
            final List<ExportedSystem.Finding> findings, final String application) {
        return cells.stream().map(cell -> cell == null ? null : new DeploymentView.MatrixCell(cell.environment(),
            cell.charts(), cell.ref(), cell.commit(), cell.images(), cell.rendering().name(), cell.resources(),
            found(findings, cell.environment(), application), cell.differs())).toList();
    }

    /** The number of findings about an application in an environment. */
    private static int found(final List<ExportedSystem.Finding> findings, final String environment,
            final String application) {
        return (int) findings.stream().filter(finding -> application.equals(finding.participant())
            && finding.subject() != null && finding.subject().startsWith(environment + " ")).count();
    }

    private static List<DeploymentView.CatalogRow> catalog(final Catalog catalog,
            final java.util.function.Function<String, ElementRef> specifications) {
        final Map<String, String> applications = new TreeMap<>();
        catalog.applications().forEach((application, component) -> applications.put(component, application));
        return catalog.entries().stream().filter(entry -> entry.kind() != CatalogEntry.Kind.LOCATION)
            .map(entry -> {
                final Optional<CatalogEntry> system = named(catalog, CatalogEntry.Kind.PRODUCT_SYSTEM,
                    entry.system());
                final String area = !blank(entry.area()) ? entry.area()
                    : system.map(CatalogEntry::area).filter(name -> !blank(name)).orElse(null);
                return new DeploymentView.CatalogRow(entry.kind().name().toLowerCase(Locale.ROOT), entry.name(),
                    entry.title(), entry.owner(), catalog.systemTitle(entry.system()),
                    entry.kind() == CatalogEntry.Kind.COMPONENT
                        && applications.containsKey(entry.name()) ? ElementRef.application(applications.get(
                            entry.name())) : null, entry.place(), entry.lifecycle(), entry.provides(),
                    entry.consumes(), links(entry), area, system.map(DeploymentViews::links).orElse(List.of()),
                    named(catalog, CatalogEntry.Kind.BUSINESS_AREA, area).map(DeploymentViews::links)
                        .orElse(List.of()), entry.kind() == CatalogEntry.Kind.API ? specifications.apply(entry.name())
                            : null);
            }).toList();
    }

    /** The entry of a kind with a name, e.g. the product system a component names. */
    private static Optional<CatalogEntry> named(final Catalog catalog, final CatalogEntry.Kind kind,
            final String name) {
        return blank(name) ? Optional.empty() : catalog.entries().stream()
            .filter(entry -> entry.kind() == kind && entry.name().equals(name)).findFirst();
    }

    /** The links of an entry as title and address. */
    private static List<DeploymentView.CatalogLink> links(final CatalogEntry entry) {
        return entry.links().entrySet().stream().map(link -> new DeploymentView.CatalogLink(link.getKey(),
            link.getValue())).toList();
    }

    private static boolean blank(final String text) {
        return text == null || text.isBlank();
    }

    private static DeploymentView.FindingRow finding(final ExportedSystem.Finding finding) {
        return new DeploymentView.FindingRow(finding.severity(), finding.category(), category(finding)
            .flatMap(SystemFinding.Category::code).orElse(null), finding.participant(), finding.subject(),
            finding.message());
    }


    private static DeploymentView.Properties properties(final DeploymentModel model,
            final List<ExportedSystem.Finding> findings, final String application) {
        final List<String> environments = model.placements().stream()
            .filter(placement -> placement.application().equals(application))
            .map(DeploymentModel.Placement::environment).toList();
        final List<DeploymentView.PropertyRow> rows = model.properties().stream()
            .filter(property -> property.application().equals(application))
            .map(property -> new DeploymentView.PropertyRow(property.key(), property.channels(), environments
                .stream().map(environment -> property.values().stream()
                    .filter(value -> value.environment().equals(environment)).findFirst()
                    .map(DeploymentViews::cell).orElse(new DeploymentView.PropertyCell(environment, "", null,
                        PropertyValues.Source.NONE.name(), "", "", List.of(), "", List.of(), null))).toList(),
                property.readers().stream().map(reader -> new ElementRef(ElementRef.Kind.TYPE, application,
                    reader.contains("#") ? reader.substring(0, reader.indexOf('#')) : reader,
                    DeploymentSections.readerLabel(reader))).toList()))
            .toList();
        return new DeploymentView.Properties(ElementRef.application(application), environments, rows, findings
            .stream().filter(finding -> category(finding)
                .filter(SystemFinding.Category.PROPERTY_WITHOUT_VALUE::equals)
                .isPresent() && application.equals(finding.participant())).map(DeploymentViews::finding).toList());
    }

    private static DeploymentView.Reachability reachability(final DeploymentModel model,
            final List<ExportedSystem.Finding> findings, final String application) {
        final List<DeploymentView.AccessRow> rows = model.reachability().stream()
            .filter(reach -> application == null || reach.application().equals(application))
            .map(reach -> new DeploymentView.AccessRow(ElementRef.application(reach.application()),
                reach.environment(), reach.access(), reach.hosts(), reach.path(), reach.operations(),
                reach.management(), List.of())).toList();
        return new DeploymentView.Reachability(application == null ? null : ElementRef.application(application),
            rows, findings.stream().filter(finding -> category(finding).filter(category -> category
                == SystemFinding.Category.ACCESS_WITHOUT_ENDPOINT
                || category == SystemFinding.Category.MANAGEMENT_ENDPOINT_EXPOSED).isPresent()
                && (application == null || application.equals(finding.participant()))).map(DeploymentViews::finding)
                .toList());
    }

    private static DeploymentView.Comparison comparison(final DeploymentModel model,
            final DeploymentQuery.Comparison query) {
        final List<String> environments = model.placements().stream()
            .filter(placement -> placement.application().equals(query.application()))
            .map(DeploymentModel.Placement::environment).toList();
        for (final String environment : List.of(query.from(), query.to())) {
            if (!environments.contains(environment)) {
                throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown delivery of "
                    + query.application() + " in " + environment);
            }
        }
        return new DeploymentView.Comparison(ElementRef.application(query.application()), query.from(), query.to(),
            environments, DeploymentComparison.compare(query.application(), model, query.from(), model, query.to())
                .stream().map(difference -> new DeploymentView.DifferenceRow(difference.aspect().name(),
                    difference.subject(), difference.before(), difference.after())).toList());
    }

    private static DeploymentView.Mesh mesh(final DeploymentModel model, final List<ExportedSystem.Finding> findings) {
        final Set<SystemFinding.Category> categories = Set.of(SystemFinding.Category.CALL_WITHOUT_PERMISSION,
            SystemFinding.Category.PERMISSION_WITHOUT_CALL, SystemFinding.Category.RETRY_DUPLICATED,
            SystemFinding.Category.TIMEOUT_DUPLICATED);
        return new DeploymentView.Mesh(model.meshRules().stream().map(rule -> new DeploymentView.MeshRow(rule.from(),
            rule.to(), rule.environment(), rule.kind().name(), rule.text(), rule.resource())).toList(),
            findings.stream().filter(finding -> category(finding).filter(categories::contains).isPresent())
                .map(DeploymentViews::finding).toList());
    }

    private static DeploymentView.PropertyCell cell(final PropertyValues.EnvironmentValue value) {
        return new DeploymentView.PropertyCell(value.environment(), value.profile(), value.value(),
            value.source().name(), value.variable(), value.holder(), value.origins().stream()
                .map(DeploymentViews::link).toList(), value.place(), value.entries().stream()
                .map(DeploymentViews::link).toList(), null);
    }
    private static DeploymentView.Tree tree(final ExportedDeployment deployment, final String environment,
            final String application) {
        final ResourceTreeDrawing drawing = deployment.tree(environment, application).orElseThrow(() ->
            new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown delivery of " + application + " in "
                + environment));
        final List<String> environments = deployment.model().placements().stream()
            .filter(placement -> placement.application().equals(application))
            .map(DeploymentModel.Placement::environment).toList();
        return new DeploymentView.Tree(environment, ElementRef.application(application), environments,
            drawing.sources().stream().map(DeploymentViews::card).toList(), drawing.frames().stream()
                .map(frame -> new DeploymentView.TreeFrame(frame.namespace(), frame.rows().stream()
                    .map(row -> new DeploymentView.TreeRow(row.group().name(), row.cards().stream()
                        .map(DeploymentViews::card).toList())).toList())).toList(),
            drawing.edges().stream().map(edge -> new DeploymentView.TreeEdge(edge.from(), edge.to(), edge.label()))
                .toList(), List.of());
    }

    private static DeploymentView.TreeCard card(final ResourceTreeDrawing.Card card) {
        final ResourceTreeDrawing.Target target = card.target() == null ? ResourceTreeDrawing.Target.NONE
            : card.target();
        return new DeploymentView.TreeCard(card.id(), card.kind(), card.name(), card.lines(), card.findings(),
            target.kind().name(), target.key(), target.source() == null ? null : link(target.source()));
    }

    private static DeploymentView.SourceLink link(final SourceLocation source) {
        return new DeploymentView.SourceLink(source.repository(), source.ref(), source.commit(), source.path(),
            source.line(), SourceLinks.hosted(source.repository(), null, source.commit() == null
                || source.commit().isEmpty() ? source.ref() : source.commit(), source.path(), source.line())
                .orElse(null));
    }

    private static DeploymentView.ResourceDetail resource(final ExportedDeployment deployment,
            final List<ExportedSystem.Finding> findings, final DeploymentQuery.Resource query) {
        for (final Delivery delivery : deployment.model().deliveries(query.environment(), query.application())) {
            for (final Resource resource : delivery.resources()) {
                if (resource.kind().equals(query.kind()) && resource.name().equals(query.name())
                    && Objects.equals(resource.namespace(), query.namespace())) {
                    final String subject = query.environment() + " " + delivery.definition() + " " + resource.key();
                    final SourceLocation source = resource.template() == null ? null : new SourceLocation(
                        delivery.chart().repository(), delivery.chart().ref(), delivery.chart().commit(),
                        delivery.chart().file(resource.template()), resource.line());
                    return new DeploymentView.ResourceDetail(query.environment(), ElementRef.application(
                        query.application()), resource.kind(), resource.apiGroup(), resource.name(),
                        resource.namespace(), resource.labels(), resource.references(), resource.template(),
                        resource.line(), concept(resource.concept()), facts(resource.concept()),
                        source == null ? null : link(source), findings.stream()
                            .filter(finding -> subject.equals(finding.subject())).map(DeploymentViews::finding)
                            .toList(), resource.manifest());
                }
            }
        }
        throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown resource " + query.kind() + "/"
            + query.name() + " of " + query.application() + " in " + query.environment());
    }

    /** The kind of a concept in kebab case, e.g. {@code connection-rule}; {@code null} without. */
    static String concept(final ResourceConcept concept) {
        return concept == null ? null : concept.getClass().getSimpleName().replaceAll("([a-z])([A-Z])", "$1-$2")
            .toLowerCase(Locale.ROOT);
    }

    /** The components of a concept as label and text, without empty ones. */
    private static List<DeploymentView.Fact> facts(final ResourceConcept concept) {
        final List<DeploymentView.Fact> result = new ArrayList<>();
        if (concept == null) {
            return result;
        }
        for (final RecordComponent component : concept.getClass().getRecordComponents()) {
            try {
                final String text = text(component.getAccessor().invoke(concept));
                if (!text.isEmpty()) {
                    result.add(new DeploymentView.Fact(component.getName(), text));
                }
            } catch (final IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("Cannot read " + component.getName(), e);
            }
        }
        return result;
    }

    private static String text(final Object value) {
        return switch (value) {
            case null -> "";
            case Map<?, ?> map -> map.entrySet().stream().map(entry -> entry.getKey() + "=" + text(entry.getValue()))
                .sorted().collect(Collectors.joining(", "));
            case Collection<?> list -> list.stream().map(DeploymentViews::text).collect(Collectors.joining(", "));
            case Boolean flag -> flag ? "yes" : "";
            case java.time.Duration duration -> de.kimmlingen.dddlens.domain.deployment.DurationText.of(duration);
            case Record record -> record.toString().replaceFirst("^[A-Za-z]+\\[", "").replaceFirst("]$", "");
            default -> value.toString();
        };
    }

    private static Map<String, DeploymentView.Icon> icons(final DeploymentModel model) {
        final Map<String, DeploymentView.Icon> result = new TreeMap<>();
        model.icons().forEach((kind, icon) -> result.put(kind, new DeploymentView.Icon(icon.origin().name(),
            icon.svg(), icon.svgSmall())));
        return result;
    }
}
