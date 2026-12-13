package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffExportPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.ChangeKind;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.DiffSummary;
import de.kimmlingen.dddlens.domain.diff.EdgeChange;
import de.kimmlingen.dddlens.domain.diff.FindingChange;
import de.kimmlingen.dddlens.domain.diff.GroupState;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.RelationChange;
import de.kimmlingen.dddlens.domain.diff.StateInfo;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ContextRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.InterfaceRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ParticipantChange;
import de.kimmlingen.dddlens.domain.diff.TypeChange;
import de.kimmlingen.dddlens.domain.diff.TypeSnapshot;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the result of a comparison as JSON document {@code architecture-diff.json} (format version 1): complete even
 * if the report is shortened, lists sorted, qualified names, no time stamps and no finding messages, which depend on
 * the language. Readers use the codes and categories.
 */
public class DiffExportAdapter implements DiffExportPort {

    /** Version of the format; it rises only with incompatible changes. */
    public static final int FORMAT_VERSION = 1;

    private static final String LINE_FEED = "\n";

    private static final String CHANGE = "change";

    private static final String ADDED = "added";

    private static final String REMOVED = "removed";

    private final ObjectWriter writer;

    /**
     * Creates the adapter.
     */
    public DiffExportAdapter() {
        final DefaultIndenter indenter = new DefaultIndenter("  ", LINE_FEED);
        final DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
            .withSeparators(Separators.createDefaultInstance()
                .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
                .withObjectEmptySeparator("")
                .withArrayEmptySeparator(""));
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        this.writer = new ObjectMapper().writer(printer);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final ModelDiff diff, final Map<DiffCondition, Integer> failed) {
        final Map<String, Object> document = new LinkedHashMap<>();
        document.put("formatVersion", FORMAT_VERSION);
        document.put("kind", "application");
        document.putAll(application(diff));
        document.put("failedConditions", conditions(failed));
        return write(document);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final WorkspaceDiff diff, final Map<DiffCondition, Integer> failed) {
        final Map<String, Object> document = new LinkedHashMap<>();
        document.put("formatVersion", FORMAT_VERSION);
        document.put("kind", "workspace");
        document.put("name", diff.name());
        document.put("from", diff.from());
        document.put("to", diff.to());
        document.put("applications", diff.applications().stream().map(DiffExportAdapter::application).toList());
        document.put("system", diff.system() == null ? null : system(diff.system()));
        document.put("systemSkippedReason", diff.systemSkippedReason());
        document.put("failedConditions", conditions(failed));
        return write(document);
    }

    private Document write(final Map<String, Object> document) {
        try {
            return new Document(DiffOutput.EXPORT_FILE, writer.writeValueAsString(document) + LINE_FEED);
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot export the comparison", e);
        }
    }

    private static List<String> conditions(final Map<DiffCondition, Integer> failed) {
        return failed.keySet().stream().map(DiffCondition::text).toList();
    }

    private static Map<String, Object> application(final ApplicationDiff application) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", application.name());
        result.put("state", application.state().name().toLowerCase(Locale.ROOT).replace('_', '-'));
        result.put("reason", application.reason());
        result.put("diff", application.diff() == null ? null : application(application.diff()));
        return result;
    }

    private static Map<String, Object> application(final ModelDiff diff) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", state(diff.from()));
        result.put("to", state(diff.to()));
        result.put("sameApplication", diff.sameApplication());
        result.put("summary", summary(diff.summary()));
        result.put("types", diff.types().stream().map(DiffExportAdapter::type).toList());
        result.put("relations", diff.relations().stream().map(DiffExportAdapter::relation).toList());
        final Map<String, Object> edges = group(diff.edgesState());
        edges.put("changes", diff.edges().stream().map(DiffExportAdapter::edge).toList());
        result.put("edges", edges);
        result.put("placement", group(diff.placementState()));
        result.put("findings", diff.findings().stream().map(DiffExportAdapter::finding).toList());
        return result;
    }

    private static Map<String, Object> state(final StateInfo state) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("label", state.label());
        result.put("applicationVersion", state.applicationVersion());
        result.put("generatorVersion", state.generatorVersion());
        result.put("revision", state.revision());
        return result;
    }

    private static Map<String, Object> summary(final DiffSummary summary) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("typesAdded", summary.typesAdded());
        result.put("typesRemoved", summary.typesRemoved());
        result.put("typesMoved", summary.typesMoved());
        result.put("rolesChanged", summary.rolesChanged());
        result.put("detailsChanged", summary.detailsChanged());
        result.put("assignmentsChanged", summary.assignmentsChanged());
        result.put("placementsChanged", summary.placementsChanged());
        result.put("relationsAdded", summary.relationsAdded());
        result.put("relationsRemoved", summary.relationsRemoved());
        result.put("edgesAdded", summary.edgesAdded());
        result.put("edgesRemoved", summary.edgesRemoved());
        result.put("findingsNew", summary.findingsNew());
        result.put("findingsResolved", summary.findingsResolved());
        result.put("newUnassigned", summary.newUnassigned());
        result.put("newErrors", summary.newErrors());
        return result;
    }

    private static Map<String, Object> type(final TypeChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", change.type());
        result.put("previousName", change.previousName());
        result.put("kinds", change.kinds().stream().map(ChangeKind::name).toList());
        result.put("before", snapshot(change.before()));
        result.put("after", snapshot(change.after()));
        return result;
    }

    private static Map<String, Object> snapshot(final TypeSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("roles", snapshot.roles());
        result.put("details", snapshot.details());
        result.put("sources", snapshot.sources());
        result.put("layer", snapshot.layer());
        result.put("module", snapshot.module());
        return result;
    }

    private static Map<String, Object> relation(final RelationChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.added() ? ADDED : REMOVED);
        result.put("from", change.relation().from());
        result.put("to", change.relation().to());
        result.put("kind", change.relation().kind());
        result.put("label", change.relation().label());
        result.put("cardinality", change.relation().cardinality());
        return result;
    }

    private static Map<String, Object> group(final GroupState state) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("state", state.comparable() ? "compared" : "not-comparable");
        result.put("missingIn", state.missingIn());
        return result;
    }

    private static Map<String, Object> edge(final EdgeChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.added() ? ADDED : REMOVED);
        result.put("category", change.category().name());
        result.put("subject", change.subject());
        result.put("owner", change.owner());
        return result;
    }

    private static Map<String, Object> finding(final FindingChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.added() ? "new" : "resolved");
        result.put("code", change.finding().code());
        result.put("category", change.finding().category());
        result.put("severity", change.finding().severity());
        result.put("type", change.finding().type());
        return result;
    }

    private static Map<String, Object> system(final SystemDiff diff) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("participants", diff.participants().stream().map(DiffExportAdapter::participant).toList());
        result.put("interfaceRelations", diff.interfaceRelations().stream().map(DiffExportAdapter::connection)
            .toList());
        result.put("contextRelations", diff.contextRelations().stream().map(DiffExportAdapter::relationship)
            .toList());
        result.put("conceptualRelations", diff.conceptLinks().stream().map(change -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(CHANGE, change.added() ? ADDED : REMOVED);
            entry.put("from", change.link().from());
            entry.put("fromPartition", change.link().fromPartition().isEmpty() ? null : change.link().fromPartition());
            entry.put("to", change.link().to());
            entry.put("concepts", change.link().concepts());
            return entry;
        }).toList());
        result.put("deployment", diff.deployment().stream().map(change -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("environment", change.environment());
            entry.put("application", change.application());
            entry.put("aspect", change.aspect().name().toLowerCase(Locale.ROOT));
            entry.put("subject", change.subject());
            entry.put("before", change.before());
            entry.put("after", change.after());
            return entry;
        }).toList());
        return result;
    }

    private static Map<String, Object> participant(final ParticipantChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.before() == null ? ADDED : change.after() == null ? REMOVED : "changed");
        result.put("name", change.name());
        result.put("before", participant(change.before()));
        result.put("after", participant(change.after()));
        return result;
    }

    private static Map<String, Object> participant(final Participant participant) {
        if (participant == null) {
            return null;
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", participant.type());
        result.put("state", participant.state());
        return result;
    }

    private static Map<String, Object> connection(final InterfaceRelationChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.added() ? ADDED : REMOVED);
        result.put("from", change.link().from());
        result.put("to", change.link().to());
        result.put("interface", change.link().interfaceType());
        result.put("client", change.link().client());
        result.put("source", change.link().source());
        return result;
    }

    private static Map<String, Object> relationship(final ContextRelationChange change) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(CHANGE, change.before() == null ? ADDED : change.after() == null ? REMOVED : "changed");
        result.put("downstream", change.link().downstream());
        result.put("upstream", change.link().upstream());
        result.put("before", kind(change.before()));
        result.put("after", kind(change.after()));
        return result;
    }

    private static Map<String, Object> kind(final ContextLink link) {
        if (link == null) {
            return null;
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", link.kind());
        result.put("kindOrigin", link.kindOrigin());
        return result;
    }
}
