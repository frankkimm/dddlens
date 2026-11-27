package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.model.PageEntry;
import de.kimmlingen.dddlens.application.port.out.SystemReportPort;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ConceptualRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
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
import java.util.List;
import java.util.Locale;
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
        body.append(section(texts.get("diagrams"))).append(diagrams(settings, texts));
        body.append(section(texts.get("participants"))).append(participants(system, texts));
        final List<ApplicationParticipant> applications = system.participants().stream()
            .filter(ApplicationParticipant.class::isInstance).map(ApplicationParticipant.class::cast).toList();
        if (applications.stream().anyMatch(application -> application.offered().stream()
            .anyMatch(offered -> offered.kind() != InterfaceKind.JAVA_API))) {
            body.append(section(texts.get("interfaces"))).append(interfaces(applications, texts));
        }
        if (applications.stream().anyMatch(application -> !application.channels().isEmpty())) {
            body.append(section(texts.get("channels"))).append(channels(applications, texts));
        }
        if (applications.stream().anyMatch(application -> application.database() != null)) {
            body.append(section(texts.get("databases"))).append(databases(applications, texts));
        }
        body.append(section(texts.get("connections"))).append(connections(system, texts));
        body.append(section(texts.get("relationships"))).append(relationships(system, texts));
        if (system.participants().stream().anyMatch(participant -> participant instanceof ApplicationParticipant
            application && application.framed())) {
            body.append(section(texts.get("innerRelations"))).append(innerRelations(system, texts));
        }
        if (!system.conceptualRelations().isEmpty()) {
            body.append(section(texts.get("conceptual"))).append(conceptual(system, texts));
        }
        final List<SystemFinding> open = system.findings().stream().filter(finding -> OPEN.contains(
            finding.category())).toList();
        if (!open.isEmpty()) {
            final StringBuilder rows = new StringBuilder(header(texts, "application", "location", "message"));
            open.forEach(finding -> rows.append(row(escape(finding.participant()), escape(finding.subject()),
                escape(finding.message()))));
            body.append(section(texts.get("open"))).append(table(rows));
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
            return "<ul>\n" + link(SystemDiagramAdapter.COMPONENTS + ".html", texts.get("components"))
                + link(SystemDiagramAdapter.CONTEXT_MAP + ".html", texts.get("contextMap")) + "</ul>\n";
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

    private static String channels(final List<ApplicationParticipant> applications, final SystemTexts texts) {
        final StringBuilder rows = new StringBuilder(header(texts, "application", "name", "technology",
            "direction", "location"));
        for (final ApplicationParticipant application : applications) {
            for (final MessageChannel channel : application.channels()) {
                rows.append(row(escape(application.name()), escape(channel.named() ? channel.name()
                    : texts.get("unnamed")), channel.technology().label(),
                    escape(texts.get("direction." + channel.flow().label())), escape(channel.location())));
            }
        }
        return table(rows);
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

    private static String findings(final SystemModel system, final SystemTexts texts) {
        if (system.findings().isEmpty()) {
            return "<p>" + escape(texts.get("noFindings")) + "</p>\n";
        }
        final StringBuilder rows = new StringBuilder(header(texts, "severity", "category", "application", "subject",
            "message"));
        for (final SystemFinding finding : system.findings()) {
            rows.append("<tr><td").append(finding.severity() == Severity.ERROR ? " class=\"error\"" : "").append('>')
                .append(finding.severity().name().toLowerCase(Locale.ROOT)).append("</td><td>")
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

    private static String section(final String title) {
        return "<h2>" + escape(title) + "</h2>\n";
    }

    private static String link(final String href, final String label) {
        return "<li><a href=\"" + escape(href) + "\">" + escape(label) + "</a></li>\n";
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
