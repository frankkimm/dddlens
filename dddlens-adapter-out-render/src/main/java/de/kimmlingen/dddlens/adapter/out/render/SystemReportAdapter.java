package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemReportPort;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentMatrix;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ConceptualRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
import de.kimmlingen.dddlens.domain.system.SystemContracts;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Writes the report of the system overview as {@code index.html} in the output directory of the system: summary,
 * links to the diagrams, participants, connections with their source, relationships with kind, origin and evidence,
 * and findings. The page has no time stamp, so the same system gives the same file.
 */
public class SystemReportAdapter implements SystemReportPort {

    /** File name of the report. */
    public static final String FILE_NAME = "index.html";

    private static final int EVIDENCE_SHOWN = 10;

    /** Findings of recognitions that could not determine a target or a name; they are listed as open. */
    private static final java.util.Set<SystemFinding.Category> OPEN = java.util.Set.of(
        SystemFinding.Category.TARGET_UNKNOWN, SystemFinding.Category.CHANNEL_UNNAMED,
        SystemFinding.Category.INTERFACE_UNRESOLVED);

    /**
     * {@inheritDoc}.
     */
    @Override
    public Path write(final SystemModel system, final SystemSettings settings) {
        final SystemTexts texts = SystemTexts.of(settings);
        final StringBuilder body = new StringBuilder();
        body.append(section(texts.get("summary"))).append("<p>").append(escape(summary(system, texts)))
            .append("</p>\n");
        // the systems and the contracts of HTTP operations are shown by the system page of the page model, the web UI
        // and the export; the pictures here carry the legend of the systems
        body.append(section(texts.get("diagrams"))).append(diagrams(settings, texts));
        section(body, texts.get("participants"), participants(system, texts));
        final List<ApplicationParticipant> applications = system.participants().stream()
            .filter(ApplicationParticipant.class::isInstance).map(ApplicationParticipant.class::cast).toList();
        if (applications.stream().anyMatch(application -> application.offered().stream()
            .anyMatch(offered -> offered.kind() != InterfaceKind.JAVA_API))) {
            section(body, texts.get("interfaces"), interfaces(applications, texts));
        }
        if (applications.stream().anyMatch(application -> !application.channels().isEmpty())) {
            section(body, texts.get("channels"), channels(applications, system.contracts(), texts));
        }
        if (!system.contracts().isEmpty()) {
            section(body, texts.get("contracts"), contracts(system.contracts(), texts));
        }
        if (applications.stream().anyMatch(application -> application.database() != null)) {
            section(body, texts.get("databases"), databases(applications, texts));
        }
        section(body, texts.get("connections"), connections(system, texts));
        section(body, texts.get("relationships"), relationships(system, texts));
        if (system.participants().stream().anyMatch(participant -> participant instanceof ApplicationParticipant
            application && application.framed())) {
            section(body, texts.get("innerRelations"), innerRelations(system, texts));
        }
        if (!system.conceptualRelations().isEmpty()) {
            section(body, texts.get("conceptual"), conceptual(system, texts));
        }
        final List<SystemFinding> open = system.findings().stream().filter(finding -> OPEN.contains(
            finding.category())).toList();
        if (!open.isEmpty()) {
            final StringBuilder rows = new StringBuilder(header(texts, "application", "location", "message"));
            open.forEach(finding -> rows.append(row(escape(finding.participant()), escape(finding.subject()),
                escape(finding.message()))));
            body.append(section(texts.get("open"))).append(table(rows));
        }
        if (!system.frontends().isEmpty()) {
            body.append(section(texts.get("frontends")));
            system.frontends().forEach(frontend -> body.append(frontend(frontend, settings, texts)));
        }
        if (!system.deployment().placements().isEmpty()) {
            body.append("<h2 id=\"deployment\">").append(escape(texts.get("deployment"))).append("</h2>\n")
                .append(deployment(system, settings, texts));
        }
        if (system.catalog().entries().stream().anyMatch(entry -> entry.kind() != CatalogEntry.Kind.LOCATION)) {
            body.append("<h2 id=\"catalog\">").append(escape(texts.get("catalog"))).append("</h2>\n")
                .append(catalog(system, texts));
        }
        body.append(section(texts.get("findings"))).append(findings(system, texts));
        return SystemDiagramAdapter.text(settings.output().resolve(FILE_NAME),
            HtmlPages.document(texts.get("report"), body.toString(), texts.language()));
    }

    /**
     * Shows the images of the system diagrams when they were rendered, the image of the text form of the page first
     * and switchable to the other one; otherwise links the pages drawing the diagrams in the browser.
     */
    private static String diagrams(final SystemSettings settings, final SystemTexts texts) {
        final List<PageEntry> entries = List.of(entry(settings, texts, SystemDiagramAdapter.COMPONENTS, "components"),
            entry(settings, texts, SystemDiagramAdapter.CONTEXT_MAP, "contextMap"));
        if (entries.stream().allMatch(entry -> entry.image() == null)) {
            return "<ul>\n" + systemDiagram(settings, SystemDiagramAdapter.COMPONENTS, texts.get("components"))
                + systemDiagram(settings, SystemDiagramAdapter.CONTEXT_MAP, texts.get("contextMap")) + "</ul>\n";
        }
        final StringBuilder html = new StringBuilder(HtmlPages.switcher(entries, texts.get("rendering")));
        for (final PageEntry entry : entries) {
            html.append("<h3>").append(escape(entry.title())).append("</h3>\n")
                .append(HtmlPages.figure(entry, texts.get("missing"), texts.get("interactive")));
        }
        return html.append(HtmlPages.switchScript()).toString();
    }

    private static PageEntry entry(final SystemSettings settings, final SystemTexts texts, final String name,
            final String title) {
        final ImageSource first = settings.page().source();
        final ImageSource second = first == ImageSource.PLANTUML ? ImageSource.NOMNOML : ImageSource.PLANTUML;
        final String image = existing(settings, name + first.imageSuffix());
        final String other = existing(settings, name + second.imageSuffix());
        final String shown = image != null ? image : other;
        final ImageSource shownSource = image != null ? first : second;
        final String alternative = image != null ? other : null;
        return new PageEntry("", texts.get(title), shown, existing(settings, name
            + (shownSource == ImageSource.PLANTUML ? ".puml" : ".nomnoml")), label(shownSource), alternative,
            alternative == null ? null : label(second), existing(settings, name + ".html"));
    }

    private static String existing(final SystemSettings settings, final String fileName) {
        return Files.isRegularFile(settings.output().resolve(fileName)) ? fileName : null;
    }

    private static String label(final ImageSource source) {
        return source == ImageSource.PLANTUML ? "PlantUML" : "nomnoml";
    }

    private static String summary(final SystemModel system, final SystemTexts texts) {
        final long applications = system.participants().stream().filter(ApplicationParticipant.class::isInstance)
            .count();
        return MessageFormat.format(texts.get("counts"), applications,
            system.participants().size() - applications, system.interfaceRelations().size(),
            system.contextRelations().size(), system.count(Severity.ERROR), system.count(Severity.WARNING),
            system.count(Severity.INFO));
    }

    private static String participants(final SystemModel system, final SystemTexts texts) {
        final boolean classified = system.participants().stream()
            .anyMatch(participant -> participant.classification() != null);
        final StringBuilder rows = new StringBuilder(classified
            ? header(texts, "name", "kind", "classification", "status", "boundedContexts", "offers", "uses")
            : header(texts, "name", "kind", "status", "boundedContexts", "offers", "uses"));
        for (final SystemParticipant participant : system.participants()) {
            final List<String> cells = new ArrayList<>();
            cells.add(escape(participant.name()));
            if (participant instanceof ApplicationParticipant application) {
                cells.add(escape(texts.get("application")));
                classification(cells, classified, participant);
                cells.add(escape(application.analysed() ? texts.get("analysed")
                    : texts.get("notAnalysed") + " (" + application.failure() + ")"));
                cells.add(escape(application.boundedContexts().stream().map(BoundedContext::name)
                    .collect(Collectors.joining(", "))));
                cells.add(list(application.offered().stream().map(OfferedInterface::type)
                    .map(TypeRef::qualifiedName).collect(Collectors.toCollection(TreeSet::new)).stream().toList()));
                cells.add(list(application.clients().stream().map(UsedInterface::client).map(TypeRef::qualifiedName)
                    .collect(Collectors.toCollection(TreeSet::new)).stream().toList()));
            } else if (participant instanceof ExternalParticipant external) {
                cells.add(external.system().kind().fileName());
                classification(cells, classified, participant);
                final String description = external.system().description() == null ? ""
                    : escape(external.system().description());
                cells.add(external.system().planned() ? escape(texts.get("planned"))
                    + (description.isEmpty() ? "" : " — " + description) : description);
                cells.add("");
                cells.add("");
                cells.add("");
            }
            rows.append(row(cells.toArray(String[]::new)));
        }
        return table(rows);
    }

    /**
     * HTTP interfaces the adapters declare themselves: per adapter its kind and the endpoints with method and path.
     */
    private static String interfaces(final List<ApplicationParticipant> applications, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "application", "adapter", "kind", "endpoints"));
        for (final ApplicationParticipant application : applications) {
            application.offered().stream().filter(offered -> offered.kind() != InterfaceKind.JAVA_API)
                .forEach(offered -> rows.append(row(escape(application.name()),
                    escape(offered.adapter().qualifiedName()), escape(offered.kind().label()),
                    list(offered.operations().stream().map(Operation::http).filter(java.util.Objects::nonNull)
                        .map(endpoint -> endpoint.method() + " " + endpoint.path()
                            + (endpoint.page() ? " (web)" : "")).toList()))));
        }
        return table(rows);
    }

    /**
     * Lists the channels of the applications; channels named by a configuration key show the key, its values per
     * profile and where the name comes from; with contracts each channel names its contract channel and what the
     * assignment rests on. Without such channels and contracts the table keeps its former columns.
     */
    private static String channels(final List<ApplicationParticipant> applications, final SystemContracts contracts,
            final SystemTexts texts) {
        final boolean configured = applications.stream().flatMap(application -> application.channels().stream())
            .anyMatch(channel -> channel.configuration() != null);
        final boolean contracted = !contracts.isEmpty();
        final List<String> columns = new java.util.ArrayList<>(List.of("application", "name", "technology",
            "direction"));
        if (configured) {
            columns.addAll(List.of("key", "values", "basis"));
        }
        if (contracted) {
            columns.add("contract");
        }
        columns.add("location");
        final StringBuilder rows = new StringBuilder(header(texts, columns.toArray(String[]::new)));
        for (final ApplicationParticipant application : applications) {
            for (final MessageChannel channel : application.channels()) {
                final List<String> cells = new java.util.ArrayList<>(List.of(escape(application.name()),
                    escape(channel.named() ? channel.name() : texts.get("unnamed")), channel.technology().label(),
                    escape(texts.get("direction." + channel.flow().label()))));
                if (configured) {
                    final ConfigurationValue value = channel.configuration();
                    cells.add(value == null ? "" : escape(value.key()));
                    cells.add(value == null ? "" : list(values(value, texts)));
                    cells.add(channel.source() == null ? "" : escape(texts.get("source." + channel.source().label())));
                }
                if (contracted) {
                    cells.add(channel.named() ? contracts.assignment(application.name(), channel.name())
                        .map(assignment -> escape(assignment.contractChannel() + " ("
                            + texts.get("assignment." + assignment.basis().label()) + ")")).orElse("") : "");
                }
                cells.add(escape(channel.location()));
                rows.append(row(cells.toArray(String[]::new)));
            }
        }
        return table(rows);
    }

    /**
     * Lists the channels of the contracts with address, messages and operations, and the channels of the code
     * assigned to each with what the assignment rests on.
     */
    private static String contracts(final SystemContracts contracts, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "specification", "contract", "address",
            "messages", "operations", "assigned"));
        for (final ApiSpecification specification : contracts.distinct()) {
            for (final ContractChannel channel : specification.channels()) {
                final List<String> messages = channel.messages().stream().map(message -> message.payloadSchema()
                    == null || message.payloadSchema().equals(message.name()) ? message.name()
                        : message.name() + " (" + message.payloadSchema() + ")").toList();
                final List<String> operations = specification.messageOperations().stream()
                    .filter(operation -> operation.channel().equals(channel.name()))
                    .map(operation -> operation.name() + ": " + texts.get("operation."
                        + operation.direction().name().toLowerCase(java.util.Locale.ROOT))).toList();
                final List<String> assigned = contracts.assignments().stream()
                    .filter(assignment -> assignment.specification().equals(specification.name())
                        && assignment.contractChannel().equals(channel.name()))
                    .map(assignment -> assignment.application() + ": " + assignment.channel() + " ("
                        + texts.get("assignment." + assignment.basis().label()) + ")").toList();
                rows.append(row(escape(specification.name()), escape(channel.name()),
                    channel.address() == null ? "" : escape(channel.address().text()), list(messages),
                    list(operations), list(assigned)));
            }
        }
        return table(rows);
    }

    /**
     * The values of a key per profile, the value without profile first; a value read from the environment is named as
     * such and not resolved.
     */
    private static List<String> values(final ConfigurationValue value, final SystemTexts texts) {
        final List<String> result = new java.util.ArrayList<>();
        value.values().forEach((profile, text) -> {
            final String shown = ConfigurationValue.variable(text) && text.matches("\\$\\{[A-Z0-9_]+(:[^}]*)?}")
                ? java.text.MessageFormat.format(texts.get("environment"), text.substring(2, text.length() - 1))
                : text;
            result.add((profile.equals(ConfigurationValue.DEFAULT_PROFILE) ? texts.get("profile.default") : profile)
                + ": " + shown);
        });
        return result;
    }

    private static String databases(final List<ApplicationParticipant> applications, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "application", "name", "access", "evidence"));
        for (final ApplicationParticipant application : applications) {
            if (application.database() != null) {
                rows.append(row(escape(application.name()), escape(application.databaseName().orElse("")),
                    escape(application.database().accessText()), escape(evidence(application.database().evidence()
                        .stream().map(TypeRef::simpleName).toList()))));
            }
        }
        return table(rows);
    }

    private static void classification(final List<String> cells, final boolean classified,
            final SystemParticipant participant) {
        if (classified) {
            cells.add(participant.classification() == null ? "" : participant.classification().fileName());
        }
    }

    private static String connections(final SystemModel system, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "from", "to", "source"));
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            rows.append(row(escape(end(relation.from())), escape(end(relation.to())), source(relation, texts)));
        }
        return table(rows);
    }

    private static String relationships(final SystemModel system, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "from", "to", "kind", "origin", "evidence",
            "overridden"));
        for (final ContextRelation relation : system.contextRelations()) {
            rows.append(row(escape(relation.downstream() + " (D)"), escape(relation.upstream() + " (U)"),
                escape(relation.kind() == null ? "" : relation.kind().label()),
                escape(texts.get(relation.origin() == Origin.DECLARED ? "declared"
                    : relation.origin() == Origin.SUGGESTED ? "suggested" : "none")),
                list(relation.evidence()), list(relation.overridden().stream().map(SystemReportAdapter::suggestion)
                    .toList())));
        }
        return table(rows);
    }

    /**
     * A frontend: what was read, the descriptions of interfaces per application, the routes with the calls they
     * reach and the findings at them, and all findings of the match.
     */
    private static String frontend(final AnalysedFrontend frontend, final SystemSettings settings,
            final SystemTexts texts) {
        final StringBuilder out = new StringBuilder("<h3>").append(escape(frontend.name())).append("</h3>\n");
        final String overview = FrontendDiagrams.overviewName(frontend.name());
        final String overviewLinks = diagramLinks(settings, overview);
        if (!overviewLinks.isEmpty()) {
            out.append("<p>").append(escape(texts.get("frontendOverview"))).append(": ").append(overviewLinks)
                .append("</p>\n");
        }
        if (!frontend.read()) {
            return out.append("<p>").append(escape(texts.get("frontendProblems"))).append(": ")
                .append(escape(String.join("; ", frontend.problems()))).append("</p>\n").toString();
        }
        final FrontendApplication read = frontend.frontend();
        final long matched = frontend.match().calls().stream().filter(target -> target.operation() != null).count();
        out.append("<p>").append(escape(MessageFormat.format(texts.get("frontendSummary"), read.allRoutes().size(),
            frontend.match().calls().size(), matched))).append("</p>\n");
        if (!frontend.problems().isEmpty()) {
            out.append(list(frontend.problems()));
        }
        if (!read.missingPackages().isEmpty()) {
            out.append("<p>").append(escape(texts.get("missingPackages"))).append("</p>\n")
                .append(list(read.missingPackages()));
        }
        final List<String> specifications = new ArrayList<>();
        frontend.specifications().forEach((application, specs) -> specs.forEach(spec -> specifications.add(
            spec.name() + " → " + (application.isEmpty() ? texts.get("unassigned") : application))));
        if (!specifications.isEmpty()) {
            out.append("<p>").append(escape(texts.get("frontendSpecs"))).append("</p>\n").append(list(specifications));
        }
        final FrontendReach reach = new FrontendReach();
        final StringBuilder routes = new StringBuilder(header(texts, "route", "component", "calls", "findings",
            "diagram"));
        for (final Route route : read.allRoutes()) {
            final FrontendReach.Reached reached = reach.reach(read, route);
            final Set<String> places = new LinkedHashSet<>();
            reached.calls().forEach(call -> places.add(call.source().toString()));
            final List<String> atRoute = frontend.match().findings().stream()
                .filter(finding -> places.contains(finding.element())).map(finding -> escape(finding.kind().name()
                    .toLowerCase(Locale.ROOT).replace('_', '-') + " " + finding.element())).distinct().toList();
            routes.append(row(escape("/" + route.path()), escape(route.component() == null
                ? route.redirect() == null ? "" : "→ /" + route.redirect() : route.component()),
                String.valueOf(reached.calls().size()), String.join("<br>", atRoute), route.component() == null ? ""
                    : diagramLinks(settings, FrontendDiagrams.routeName(frontend.name(), route))));
        }
        out.append(table(routes));
        if (!frontend.match().findings().isEmpty()) {
            final StringBuilder rows = new StringBuilder(header(texts, "category", "element", "reason"));
            frontend.match().findings().forEach(finding -> rows.append(row(escape(finding.kind().name()
                .toLowerCase(Locale.ROOT).replace('_', '-')), escape(finding.element()), escape(finding.reason()))));
            out.append(table(rows));
        }
        return out.toString();
    }

    private static String findings(final SystemModel system, final SystemTexts texts) {
        if (system.findings().isEmpty()) {
            return "<p>" + escape(texts.get("noFindings")) + "</p>\n";
        }
        final StringBuilder rows = new StringBuilder(header(texts, "severity", "category", "application", "subject",
            "message"));
        for (final SystemFinding finding : system.findings()) {
            rows.append("<tr><td").append(finding.severity() == Severity.ERROR ? " class=\"error\"" : "").append('>')
                .append(finding.severity().name().toLowerCase(Locale.ROOT)).append("</td><td>")
                .append(finding.category().code().map(code -> code + " ").orElse(""))
                .append(finding.category().label()).append("</td><td>").append(escape(finding.participant()))
                .append("</td><td>").append(escape(finding.subject())).append("</td><td>")
                .append(escape(finding.message())).append("</td></tr>\n");
        }
        return table(rows);
    }

    private static String source(final InterfaceRelation relation, final SystemTexts texts) {
        if (relation.source() instanceof Derived derived) {
            return escape(texts.get("derived")) + ": " + list(derived.matches().stream()
                .map(match -> match.method() + " " + match.path() + " (" + match.clientOperation() + " → "
                    + match.offeredOperation() + ")").toList());
        }
        final Declared declared = (Declared) relation.source();
        return escape(texts.get("declared") + (declared.location() == null ? "" : ", " + declared.location()));
    }

    private static String suggestion(final KindSuggestion suggestion) {
        return suggestion.kind().label() + " (" + suggestion.rule() + ": " + String.join("; ", suggestion.evidence())
            + ")";
    }

    private static String end(final InterfaceRelation.End end) {
        final String participant = end.context() == null ? end.participant()
            : end.participant() + " [" + end.context() + "]";
        return end.type() == null ? participant : participant + " · " + end.type().simpleName();
    }

    private static String innerRelations(final SystemModel system, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "application", "from", "to", "kind",
            "evidence"));
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof ApplicationParticipant application && application.framed()) {
                for (final InternalPartitionRelation relation : application.contextRelations()) {
                    rows.append(row(escape(application.name()), escape(relation.downstream()),
                        escape(relation.upstream()), relation.kind() == null ? "" : escape(relation.kind().label()),
                        escape(evidence(relation.evidence().stream().map(evidence -> evidence.from().simpleName()
                            + " → " + evidence.to().simpleName()).toList()))));
                }
            }
        }
        return table(rows);
    }

    private static String conceptual(final SystemModel system, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "from", "to", "concept", "usedBy"));
        for (final ConceptualRelation relation : system.conceptualRelations()) {
            rows.append(row(escape(relation.fromPartition() == null ? relation.from()
                : relation.from() + " [" + relation.fromPartition() + "]"), escape(relation.to()),
                escape(String.join(", ", relation.concepts().stream().map(TypeRef::simpleName).toList())),
                escape(evidence(relation.usedBy().stream().map(TypeRef::simpleName).toList()))));
        }
        return table(rows);
    }

    /**
     * The first ten entries and the number of the others.
     */
    private static String evidence(final List<String> entries) {
        final int shown = Math.min(entries.size(), EVIDENCE_SHOWN);
        return String.join(", ", entries.subList(0, shown)) + (entries.size() > shown
            ? " (+" + (entries.size() - shown) + ")" : "");
    }

    /**
     * The environment matrix with chart, version and images per application and environment, each cell linked to the
     * tree of resources, and the list of the trees in their written forms.
     */
    private static String deployment(final SystemModel system, final SystemSettings settings,
            final SystemTexts texts) {
        final DeploymentModel model = system.deployment();
        final EnvironmentMatrix matrix = EnvironmentMatrix.of(model, system.catalog());
        final boolean grouped = matrix.rows().stream().anyMatch(row -> row.system() != null);
        final StringBuilder rows = new StringBuilder("<tr>")
            .append(grouped ? "<th>" + escape(texts.get("catalogSystem")) + "</th>" : "")
            .append("<th>").append(escape(texts.get("application"))).append("</th>");
        model.environments().forEach(environment -> rows.append("<th>").append(escape(environment.id()))
            .append("</th>"));
        rows.append("</tr>\n");
        final StringBuilder trees = new StringBuilder("<ul>\n");
        for (final EnvironmentMatrix.Row matrixRow : matrix.rows()) {
            final String application = matrixRow.application();
            final List<String> cells = new ArrayList<>();
            if (grouped) {
                cells.add(escape(Objects.toString(matrixRow.system(), "")));
            }
            cells.add(escape(application));
            for (final Environment environment : model.environments()) {
                final List<Delivery> deliveries = model.deliveries(environment.id(), application);
                final String name = ResourceTreeDrawing.id(environment.id(), application);
                final String shown = deliveries.stream().map(delivery -> delivery.chart().name() + " "
                    + delivery.chart().version() + (delivery.rendering() == Delivery.Rendering.RENDERED ? ""
                        : " (" + texts.get("notRendered") + ")")).collect(Collectors.joining(", "));
                cells.add(deliveries.isEmpty() ? "" : existing(settings, name + ".html") == null ? escape(shown)
                    : anchor(name + ".html", shown));
                if (!deliveries.isEmpty()) {
                    trees.append(systemDiagram(settings, name, application + " – " + environment.id()));
                }
            }
            rows.append(row(cells.toArray(String[]::new)));
        }
        return table(rows) + trees.append("</ul>\n") + mesh(model, texts);
    }

    /** The entries of the software catalogue with kind, product system, owner, lifecycle, interfaces, file and links. */
    private static String catalog(final SystemModel system, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "catalogEntry", "meshKind", "catalogSystem",
            "catalogOwner", "catalogLifecycle", "catalogApis", "catalogFile", "catalogLinks"));
        system.catalog().entries().stream().filter(entry -> entry.kind() != CatalogEntry.Kind.LOCATION)
            .forEach(entry -> rows.append(row(escape(entry.title() == null ? entry.name() : entry.title()),
                escape(entry.kind().name().toLowerCase(Locale.ROOT)),
                escape(Objects.toString(system.catalog().systemTitle(entry.system()), "")),
                escape(Objects.toString(entry.owner(), "")), escape(Objects.toString(entry.lifecycle(), "")),
                escape(String.join(", ", entry.provides()) + (entry.consumes().isEmpty() ? "" : " ← "
                    + String.join(", ", entry.consumes()))), "<code>" + escape(entry.place()) + "</code>",
                entry.links().entrySet().stream().map(link -> "<a href=\"" + escape(link.getValue()) + "\">"
                    + escape(link.getKey()) + "</a>").collect(Collectors.joining("<br>")))));
        return table(rows);
    }

    /** The rules of network and mesh at the connections of the system; empty without rules. */
    private static String mesh(final DeploymentModel model, final SystemTexts texts) {
        if (model.meshRules().isEmpty()) {
            return "";
        }
        final StringBuilder rows = new StringBuilder(header(texts, "from", "to", "meshEnvironment", "meshKind",
            "meshRule", "meshResource"));
        model.meshRules().forEach(rule -> rows.append(row(escape(rule.from()), escape(rule.to()),
            escape(rule.environment()), escape(texts.get("mesh." + rule.kind().name().toLowerCase(Locale.ROOT))),
            escape(rule.text()), "<code>" + escape(rule.resource()) + "</code>")));
        return "<h3>" + escape(texts.get("mesh")) + "</h3>\n" + table(rows);
    }

    /**
     * Adds a section with its content, or leaves it out entirely when the content is empty or a table without rows,
     * such as the contracts when no contract has a message channel.
     */
    private static void section(final StringBuilder body, final String title, final String content) {
        if (content.isBlank() || content.startsWith("<table>") && !content.contains("<td>")) {
            return;
        }
        body.append(section(title)).append(content);
    }

    private static String section(final String title) {
        return "<h2>" + escape(title) + "</h2>\n";
    }

    /**
     * Links a diagram in both forms that were written: the page drawing the nomnoml text and the PlantUML image, or
     * its text if no image was rendered; empty if neither exists.
     */
    private static String diagramLinks(final SystemSettings settings, final String name) {
        final List<String> links = new ArrayList<>();
        Optional.ofNullable(existing(settings, name + ".html")).ifPresent(page -> links.add(anchor(page, "nomnoml")));
        Optional.ofNullable(Optional.ofNullable(existing(settings, name + ImageSource.PLANTUML.imageSuffix()))
            .orElse(existing(settings, name + ".puml"))).ifPresent(file -> links.add(anchor(file, "PlantUML")));
        return String.join(" · ", links);
    }

    /** A system diagram in the list: its forms that were written, the page drawing it if none is found yet. */
    private static String systemDiagram(final SystemSettings settings, final String name, final String title) {
        final String links = diagramLinks(settings, name);
        return links.isEmpty() ? "<li><a href=\"" + escape(name + ".html") + "\">" + escape(title) + "</a></li>\n"
            : "<li>" + escape(title) + ": " + links + "</li>\n";
    }

    private static String anchor(final String href, final String label) {
        return "<a href=\"" + escape(href) + "\">" + escape(label) + "</a>";
    }


    private static String header(final SystemTexts texts, final String... keys) {
        return "<tr>" + Arrays.stream(keys).map(key -> "<th>" + escape(texts.get(key)) + "</th>")
            .collect(Collectors.joining()) + "</tr>\n";
    }

    private static String row(final String... cells) {
        return "<tr>" + Arrays.stream(cells).map(cell -> "<td>" + cell + "</td>")
            .collect(Collectors.joining()) + "</tr>\n";
    }

    private static String table(final StringBuilder rows) {
        return "<table>\n" + rows + "</table>\n";
    }

    private static String list(final List<String> items) {
        if (items.isEmpty()) {
            return "";
        }
        return "<ul>" + items.stream().map(item -> "<li>" + escape(item) + "</li>").collect(Collectors.joining())
            + "</ul>";
    }

    private static String escape(final String text) {
        return HtmlPages.escapeHtml(text);
    }
}
