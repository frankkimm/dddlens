package de.kimmlingen.dddlens.adapter.out.render.diff;

import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffReportPort;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.deployment.DeploymentComparison;
import de.kimmlingen.dddlens.domain.diff.ChangeKind;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.DiffSummary;
import de.kimmlingen.dddlens.domain.diff.EdgeCategory;
import de.kimmlingen.dddlens.domain.diff.EdgeChange;
import de.kimmlingen.dddlens.domain.diff.FindingChange;
import de.kimmlingen.dddlens.domain.diff.GroupState;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.RelationChange;
import de.kimmlingen.dddlens.domain.diff.StateInfo;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ConceptLinkChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ContextRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.InterfaceRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ParticipantChange;
import de.kimmlingen.dddlens.domain.diff.TypeChange;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes the report of a comparison in GitHub Markdown, to be pasted into a pull request unchanged: a head with both
 * states, a summary in numbers and one table per group of changes. Tables with many rows are collapsible; above the
 * maximum length the longest tables are shortened and the report names how many rows are left out.
 */
public class DiffReportAdapter implements DiffReportPort {

    private static final Set<ChangeKind> TYPE_KINDS = EnumSet.of(ChangeKind.ADDED, ChangeKind.REMOVED,
        ChangeKind.MOVED, ChangeKind.ROLE_CHANGED, ChangeKind.DETAILS_CHANGED);

    /**
     * Creates the adapter.
     */
    public DiffReportAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document render(final ModelDiff diff, final DiffOutput output, final Map<DiffCondition, Integer> failed) {
        final Labels labels = Labels.of(output.language());
        final String head = "## " + labels.get("diff.title", title(diff)) + "\n\n" + stateTable(diff, labels);
        final List<MarkdownSection> sections = new ArrayList<>();
        final StringBuilder intro = new StringBuilder();
        warning(diff, labels, intro);
        if (diff.empty()) {
            intro.append(labels.get("diff.noChange")).append("\n\n");
        } else {
            sections.add(summary(diff, labels, "###"));
        }
        sections.addAll(sections(diff, labels, "###"));
        return new Document(DiffOutput.REPORT_FILE, assemble(head + intro, sections, footer(failed, labels),
            output.maxLength(), labels));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document render(final WorkspaceDiff diff, final DiffOutput output,
            final Map<DiffCondition, Integer> failed) {
        final Labels labels = Labels.of(output.language());
        final StringBuilder head = new StringBuilder("# ").append(labels.get("diff.workspaceTitle", diff.name()))
            .append("\n\n`").append(state(diff.from(), labels)).append("` → `").append(state(diff.to(), labels))
            .append("`\n\n");
        head.append("| ").append(labels.get("diff.application")).append(" | ").append(labels.get("diff.result"))
            .append(" |\n|---|---|\n");
        diff.applications().forEach(application -> head.append("| ").append(application.name()).append(" | ")
            .append(result(application, labels)).append(" |\n"));
        head.append('\n');
        final List<MarkdownSection> sections = new ArrayList<>();
        if (diff.system() == null) {
            head.append(labels.get("diff.system.skipped." + diff.systemSkippedReason())).append("\n\n");
        } else if (!diff.system().empty()) {
            sections.addAll(system(diff.system(), labels));
        }
        if (diff.empty()) {
            head.append(labels.get("diff.noChange")).append("\n\n");
        }
        for (final ApplicationDiff application : diff.applications()) {
            if (application.diff() != null && !application.diff().empty()) {
                final MarkdownSection title = new MarkdownSection("## " + application.name(), application.name());
                final StringBuilder intro = new StringBuilder();
                warning(application.diff(), labels, intro);
                if (!intro.isEmpty()) {
                    title.note(intro.toString().strip());
                }
                sections.add(title);
                sections.add(summary(application.diff(), labels, "###"));
                sections.addAll(sections(application.diff(), labels, "###"));
            }
        }
        return new Document(DiffOutput.REPORT_FILE, assemble(head.toString(), sections, footer(failed, labels),
            output.maxLength(), labels));
    }

    private static String title(final ModelDiff diff) {
        return diff.toBasePackage().isEmpty() ? diff.to().label() : diff.toBasePackage();
    }

    private static String stateTable(final ModelDiff diff, final Labels labels) {
        final StringBuilder table = new StringBuilder("| | ").append(labels.get("diff.from")).append(" | ")
            .append(labels.get("diff.to")).append(" |\n|---|---|---|\n");
        table.append("| ").append(labels.get("diff.state")).append(" | ").append(stateCell(diff.from(), labels))
            .append(" | ").append(stateCell(diff.to(), labels)).append(" |\n");
        if (diff.from().applicationVersion() != null || diff.to().applicationVersion() != null) {
            table.append("| ").append(labels.get("diff.version")).append(" | ")
                .append(orDash(diff.from().applicationVersion())).append(" | ")
                .append(orDash(diff.to().applicationVersion())).append(" |\n");
        }
        table.append("| dddlens | ").append(orDash(diff.from().generatorVersion())).append(" | ")
            .append(orDash(diff.to().generatorVersion())).append(" |\n\n");
        return table.toString();
    }

    private static String stateCell(final StateInfo state, final Labels labels) {
        final String label = "`" + state(state.label(), labels).replace("`", "'") + "`";
        return state.revision() == null ? label : label + " (" + state.revision() + ")";
    }

    private static String state(final String label, final Labels labels) {
        return WorkspaceDiff.WORKING_COPY.equals(label) ? labels.get("diff.workingCopy") : label;
    }

    private static void warning(final ModelDiff diff, final Labels labels, final StringBuilder text) {
        if (!diff.sameApplication()) {
            text.append(labels.get("diff.warning", diff.fromBasePackage(), diff.toBasePackage())).append("\n\n");
        }
    }

    private static String result(final ApplicationDiff application, final Labels labels) {
        return switch (application.state()) {
            case COMPARED -> application.diff().empty() ? labels.get("diff.result.none")
                : labels.get("diff.result.changes", application.diff().summary().total());
            case ADDED, REMOVED -> labels.get("diff.result." + application.state().name());
            case NOT_COMPARABLE -> labels.get("diff.result.NOT_COMPARABLE",
                labels.get("diff.reason." + application.reason()));
        };
    }

    private static MarkdownSection summary(final ModelDiff diff, final Labels labels, final String level) {
        final MarkdownSection section = new MarkdownSection(level + " " + labels.get("diff.summary"),
            labels.get("diff.summary"), labels.get("diff.change"), labels.get("diff.count"));
        final DiffSummary summary = diff.summary();
        for (final ChangeKind kind : ChangeKind.values()) {
            final int count = diff.types(kind).size();
            if (count > 0) {
                section.row(labels.get("diff.summary." + kind.name()), String.valueOf(count));
            }
        }
        pair(section, labels.get("diff.summary.relations"), summary.relationsAdded(), summary.relationsRemoved());
        for (final EdgeCategory category : EdgeCategory.values()) {
            pair(section, labels.get("diff.summary.edges", labels.get("diff.edges." + category.name())),
                count(diff, category, true), count(diff, category, false));
        }
        pair(section, labels.get("diff.summary.findings"), summary.findingsNew(), summary.findingsResolved());
        return section;
    }

    private static void pair(final MarkdownSection section, final String label, final int added,
            final int removed) {
        if (added + removed > 0) {
            section.row(label, added + " / " + removed);
        }
    }

    private static int count(final ModelDiff diff, final EdgeCategory category, final boolean added) {
        return (int) diff.edges().stream().filter(change -> change.category() == category && change.added() == added)
            .count();
    }

    private static List<MarkdownSection> sections(final ModelDiff diff, final Labels labels, final String level) {
        final ExportedApplication application = new ExportedApplication(diff.toBasePackage(), null, null, null, null,
            false);
        final List<MarkdownSection> sections = new ArrayList<>();
        final MarkdownSection types = section(level, labels, "diff.section.types", "diff.type", "diff.change",
            "diff.before", "diff.after");
        final MarkdownSection assignment = section(level, labels, "diff.section.assignment", "diff.type",
            "diff.before", "diff.after");
        final MarkdownSection placement = section(level, labels, "diff.section.placement", "diff.type",
            "diff.before", "diff.after");
        for (final TypeChange change : diff.types()) {
            final String name = code(application.relative(change.type()));
            final List<ChangeKind> kinds = change.kinds().stream().filter(TYPE_KINDS::contains).toList();
            if (!kinds.isEmpty()) {
                types.row(name, kinds.stream().map(kind -> labels.get("diff.change." + kind.name()))
                    .collect(Collectors.joining(", ")), before(change, application), change.after() == null ? "–"
                    : change.after().describe());
            }
            if (change.is(ChangeKind.ASSIGNMENT_CHANGED)) {
                assignment.row(name, String.join("; ", change.before().sources()),
                    String.join("; ", change.after().sources()));
            }
            if (change.is(ChangeKind.PLACEMENT_CHANGED)) {
                placement.row(name, change.before().describePlacement(), change.after().describePlacement());
            }
        }
        if (!diff.placementState().comparable()) {
            placement.note(labels.get("diff.notComparable.placement", states(diff.placementState(), labels)));
        }
        final MarkdownSection relations = section(level, labels, "diff.section.relations", "diff.change",
            "diff.relationFrom", "diff.relationTo", "diff.kind", "diff.label");
        for (final RelationChange change : diff.relations()) {
            relations.row(labels.get(change.added() ? "diff.added" : "diff.removed"),
                code(application.relative(change.relation().from())), code(application.relative(
                    change.relation().to())), change.relation().kind(), change.relation().label());
        }
        final MarkdownSection edges = section(level, labels, "diff.section.edges", "diff.change", "diff.kind",
            "diff.element", "diff.owner");
        if (!diff.edgesState().comparable()) {
            edges.note(labels.get("diff.notComparable.edges", states(diff.edgesState(), labels)));
        }
        for (final EdgeChange change : diff.edges()) {
            edges.row(labels.get(change.added() ? "diff.added" : "diff.removed"),
                labels.get("diff.edge." + change.category().name()), element(change, application),
                change.owner() == null ? "–" : code(application.relative(change.owner())));
        }
        final MarkdownSection findings = section(level, labels, "diff.section.findings", "diff.change",
            "diff.code", "diff.severity", "diff.category", "diff.type");
        for (final FindingChange change : diff.findings()) {
            findings.row(labels.get(change.added() ? "diff.new" : "diff.resolved"), change.finding().code(),
                change.finding().severity(), change.finding().category(), change.finding().type() == null ? "–"
                    : code(application.relative(change.finding().type())));
        }
        for (final MarkdownSection section : List.of(types, assignment, placement, relations, edges, findings)) {
            if (section.hasContent()) {
                sections.add(section);
            }
        }
        return sections;
    }

    private static String before(final TypeChange change, final ExportedApplication application) {
        if (change.is(ChangeKind.MOVED)) {
            return code(application.relative(change.previousName()));
        }
        return change.before() == null ? "–" : change.before().describe();
    }

    private static String element(final EdgeChange change, final ExportedApplication application) {
        return switch (change.category()) {
            case OPERATION, TABLE, FOREIGN_KEY -> code(change.subject());
            default -> code(application.relative(change.subject()));
        };
    }

    private static String states(final GroupState state, final Labels labels) {
        return state.missingIn().stream().map(side -> "\"" + labels.get("diff." + side) + "\"")
            .collect(Collectors.joining(" " + labels.get("diff.and") + " "));
    }

    private static List<MarkdownSection> system(final SystemDiff diff, final Labels labels) {
        final List<MarkdownSection> sections = new ArrayList<>();
        sections.add(new MarkdownSection("## " + labels.get("diff.section.system"),
            labels.get("diff.section.system")));
        final MarkdownSection participants = section("###", labels, "diff.system.participants", "diff.system.name",
            "diff.change", "diff.before", "diff.after");
        for (final ParticipantChange change : diff.participants()) {
            participants.row(change.name(), labels.get(change.before() == null ? "diff.added"
                : change.after() == null ? "diff.removed" : "diff.changed"),
                change.before() == null ? "–" : change.before().describe(),
                change.after() == null ? "–" : change.after().describe());
        }
        final MarkdownSection connections = section("###", labels, "diff.system.connections", "diff.change",
            "diff.relationFrom", "diff.relationTo", "diff.system.interface", "diff.system.client");
        for (final InterfaceRelationChange change : diff.interfaceRelations()) {
            connections.row(labels.get(change.added() ? "diff.added" : "diff.removed"), change.link().from(),
                change.link().to(), change.link().interfaceType() == null ? "–" : code(change.link().interfaceType()),
                change.link().client() == null ? "–" : code(change.link().client()));
        }
        final MarkdownSection relationships = section("###", labels, "diff.system.relationships",
            "diff.system.downstream", "diff.system.upstream", "diff.before", "diff.after");
        for (final ContextRelationChange change : diff.contextRelations()) {
            relationships.row(change.link().downstream(), change.link().upstream(),
                change.before() == null ? "–" : change.before().describeKind(),
                change.after() == null ? "–" : change.after().describeKind());
        }
        final MarkdownSection concepts = section("###", labels, "diff.system.concepts", "diff.change",
            "diff.relationFrom", "diff.relationTo", "diff.system.concept");
        for (final ConceptLinkChange change : diff.conceptLinks()) {
            concepts.row(labels.get(change.added() ? "diff.added" : "diff.removed"), change.link().from()
                + (change.link().fromPartition().isEmpty() ? "" : " [" + change.link().fromPartition() + "]"),
                change.link().to(), change.link().concepts());
        }
        final MarkdownSection deployment = section("###", labels, "diff.system.deployment", "diff.system.environment",
            "diff.relationFrom", "diff.system.aspect", "diff.system.subject", "diff.before", "diff.after");
        for (final DeploymentComparison.Difference change : diff.deployment()) {
            deployment.row(change.environment() == null ? "–" : change.environment(), change.application(),
                change.aspect().name().toLowerCase(Locale.ROOT), code(change.subject()),
                change.before() == null ? "–" : code(change.before()),
                change.after() == null ? "–" : code(change.after()));
        }
        for (final MarkdownSection section : List.of(participants, connections, relationships, concepts,
            deployment)) {
            if (section.hasContent()) {
                sections.add(section);
            }
        }
        return sections;
    }

    private static MarkdownSection section(final String level, final Labels labels, final String title,
            final String... columns) {
        final String[] headers = new String[columns.length];
        for (int index = 0; index < columns.length; index++) {
            headers[index] = labels.get(columns[index]);
        }
        return new MarkdownSection(level + " " + labels.get(title), labels.get(title), headers);
    }

    private static String footer(final Map<DiffCondition, Integer> failed, final Labels labels) {
        if (failed.isEmpty()) {
            return "";
        }
        return labels.get("diff.failed", failed.entrySet().stream()
            .map(entry -> entry.getKey().text() + " (" + entry.getValue() + ")").collect(Collectors.joining(", ")))
            + "\n";
    }

    /**
     * Joins head, sections and footer; above the maximum length the section with the most shown rows is halved
     * until the report fits or no rows are left.
     */
    private static String assemble(final String head, final List<MarkdownSection> sections, final String footer,
            final int maxLength, final Labels labels) {
        String text = join(head, sections, footer, labels);
        while (maxLength > 0 && text.length() > maxLength) {
            final MarkdownSection longest = sections.stream()
                .max(Comparator.comparingInt(MarkdownSection::shownRows)).orElse(null);
            if (longest == null || longest.shownRows() == 0) {
                break;
            }
            longest.shorten(longest.shownRows() / 2);
            text = join(head, sections, footer, labels);
        }
        return text;
    }

    private static String join(final String head, final List<MarkdownSection> sections, final String footer,
            final Labels labels) {
        final StringBuilder text = new StringBuilder(head);
        sections.forEach(section -> text.append(section.render(left -> labels.get("diff.truncated", left))));
        text.append(footer);
        return text.toString().stripTrailing() + "\n";
    }

    private static String code(final String text) {
        return text == null ? "–" : "`" + text.replace("`", "'") + "`";
    }

    private static String orDash(final String text) {
        return text == null ? "–" : text;
    }
}
