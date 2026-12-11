package de.kimmlingen.dddlens.application.history.service;

import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.domain.diff.ChangeKind;
import de.kimmlingen.dddlens.domain.diff.ElementChange;
import de.kimmlingen.dddlens.domain.diff.FindingChange;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.RelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.TypeChange;
import de.kimmlingen.dddlens.domain.diff.ViewsDiff;
import de.kimmlingen.dddlens.domain.diff.ViewsDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Compares two states of the workspace for the views: applications and their interface relations from the system
 * overview, and per application types, relations, roles and findings with the logic of the architecture diff, parts,
 * use cases, interfaces and the tables they reach.
 */
public class ComparisonService {

    private static final String ADDED = "ADDED";
    private static final String REMOVED = "REMOVED";
    private static final String CHANGED = "CHANGED";

    private final StateSnapshotService states;
    private final DiffService diffs;
    private final ViewsDiffService views = new ViewsDiffService();

    /**
     * Creates the service.
     *
     * @param states the workspace in its recorded states
     * @param diffs  the architecture diff
     */
    public ComparisonService(final StateSnapshotService states, final DiffService diffs) {
        this.states = Objects.requireNonNull(states, "states");
        this.diffs = Objects.requireNonNull(diffs, "diffs");
    }

    /**
     * Compares two states.
     *
     * @param from the older state: a commit or {@link StateSnapshotService#WORKING}
     * @param to   the newer state
     * @return every element that is new, removed or changed
     */
    public View.Comparison compare(final String from, final String to) {
        final StateSnapshotService.State before = states.state(from);
        final StateSnapshotService.State after = states.state(to);
        final Differences differences = new Differences();
        final Set<String> names = new LinkedHashSet<>(after.snapshot().applications().keySet());
        names.addAll(before.snapshot().applications().keySet());
        for (final String name : names) {
            final ExportedModel old = model(before, name);
            final ExportedModel now = model(after, name);
            final ElementRef application = ElementRef.application(name);
            if (old == null && now != null) {
                differences.of(application, ADDED);
            } else if (old != null && now == null) {
                differences.of(application, REMOVED);
            } else if (old != null) {
                compare(name, old, now, differences);
            }
        }
        tables(before, after, differences);
        system(before.snapshot().system(), after.snapshot().system(), differences);
        return new View.Comparison(before.id(), after.id(), differences.list());
    }

    private void compare(final String application, final ExportedModel old, final ExportedModel now,
            final Differences differences) {
        final ModelDiff model = diffs.compare(old, now);
        final Map<String, String> moves = new HashMap<>();
        for (final TypeChange type : model.types()) {
            if (type.previousName() != null) {
                moves.put(type.previousName(), type.type());
            }
            final Difference difference = differences.of(ElementRef.type(application, type.type()),
                type.kinds().contains(ChangeKind.ADDED) ? ADDED : type.kinds().contains(ChangeKind.REMOVED)
                    ? REMOVED : CHANGED);
            type.kinds().forEach(kind -> difference.kinds.add(kind.name()));
            if (type.previousName() != null) {
                difference.details.add("moved from " + type.previousName());
            }
        }
        for (final RelationChange relation : model.relations()) {
            final Difference difference = differences.of(ElementRef.type(application, relation.relation().from()),
                CHANGED);
            difference.kinds.add("RELATION_CHANGED");
            (relation.added() ? difference.added : difference.removed)
                .add(ElementRef.type(application, relation.relation().to()));
            difference.details.add((relation.added() ? "+ " : "- ") + relation.relation().kind() + " "
                + ElementRef.simple(relation.relation().to()));
        }
        final ViewsDiff parts = views.compare(old, now, moves);
        elements(application, ElementRef.Kind.PART, parts.parts(), differences);
        elements(application, ElementRef.Kind.USE_CASE, parts.useCases(), differences);
        elements(application, ElementRef.Kind.INTERFACE, parts.interfaces(), differences);
        final boolean changed = !model.types().isEmpty() || !model.relations().isEmpty() || !parts.isEmpty();
        if (changed || !model.findings().isEmpty()) {
            final Difference difference = differences.of(ElementRef.application(application), CHANGED);
            if (!model.types().isEmpty() || !model.relations().isEmpty()) {
                difference.kinds.add("TYPES_CHANGED");
            }
            if (!parts.parts().isEmpty()) {
                difference.kinds.add("PARTS_CHANGED");
            }
            if (!parts.useCases().isEmpty()) {
                difference.kinds.add("USE_CASES_CHANGED");
            }
            if (!parts.interfaces().isEmpty()) {
                difference.kinds.add("INTERFACES_CHANGED");
            }
            if (!model.findings().isEmpty()) {
                difference.kinds.add("FINDINGS_CHANGED");
                for (final FindingChange finding : model.findings()) {
                    difference.details.add((finding.added() ? "+ " : "- ") + finding.finding().code()
                        + (finding.finding().type() == null ? "" : " " + ElementRef.simple(finding.finding().type())));
                }
            }
        }
    }

    private static void elements(final String application, final ElementRef.Kind kind,
            final List<ElementChange> changes, final Differences differences) {
        for (final ElementChange change : changes) {
            final Difference difference = differences.of(new ElementRef(kind, application, change.name(),
                kind == ElementRef.Kind.PART ? change.name() : null), change.kind().name());
            difference.kinds.add(kind.name() + "_" + change.kind().name());
            members(application, change.added(), difference.added, difference.details, "+ ");
            members(application, change.removed(), difference.removed, difference.details, "- ");
        }
    }

    private static void members(final String application, final List<String> members, final Set<ElementRef> refs,
            final List<String> details, final String sign) {
        for (final String member : members) {
            final int colon = member.indexOf(':');
            final String kind = member.substring(0, colon);
            final String name = member.substring(colon + 1);
            switch (kind) {
                case "type" -> refs.add(ElementRef.type(application, name));
                case "part" -> refs.add(new ElementRef(ElementRef.Kind.PART, application, name, name));
                case "operation" -> details.add(sign + name);
                default -> refs.add(WorkspaceIndex.target(new ExportedViews.Endpoint(kind, name, null, null)));
            }
        }
    }

    private static void tables(final StateSnapshotService.State before, final StateSnapshotService.State after,
            final Differences differences) {
        final Set<ElementRef> old = tables(before);
        final Set<ElementRef> now = tables(after);
        now.stream().filter(table -> !old.contains(table)).forEach(table -> differences.of(table, ADDED));
        old.stream().filter(table -> !now.contains(table)).forEach(table -> differences.of(table, REMOVED));
    }

    private static Set<ElementRef> tables(final StateSnapshotService.State state) {
        final Set<ElementRef> tables = new LinkedHashSet<>();
        for (final LoadedApplication loaded : state.snapshot().withModel()) {
            for (final ExportedViews.UseCase useCase : loaded.model().views().useCases()) {
                useCase.endpoints().stream().map(WorkspaceIndex::target)
                    .filter(target -> target.kind() == ElementRef.Kind.TABLE).forEach(tables::add);
            }
        }
        return tables;
    }

    private void system(final ExportedSystem old, final ExportedSystem now, final Differences differences) {
        if (old == null || now == null) {
            return;
        }
        final SystemDiff system = diffs.compare(old, now);
        for (final SystemDiff.ParticipantChange participant : system.participants()) {
            final ElementRef ref = participant(participant.name(), participant.after() != null ? now : old);
            final Difference difference = differences.of(ref, participant.before() == null ? ADDED
                : participant.after() == null ? REMOVED : CHANGED);
            difference.kinds.add("PARTICIPANT_CHANGED");
        }
        for (final SystemDiff.InterfaceRelationChange relation : system.interfaceRelations()) {
            final ExportedSystem state = relation.added() ? now : old;
            final Difference difference = differences.of(participant(relation.link().from(), state), CHANGED);
            difference.kinds.add("INTERFACE_RELATION_CHANGED");
            (relation.added() ? difference.added : difference.removed)
                .add(participant(relation.link().to(), state));
            difference.details.add((relation.added() ? "+ " : "- ") + relation.link().to() + " "
                + ElementRef.simple(relation.link().interfaceType()));
        }
    }

    private static ElementRef participant(final String name, final ExportedSystem system) {
        final boolean external = system.participants().stream()
            .anyMatch(participant -> participant.name().equals(name) && "external".equals(participant.type()));
        return external ? new ElementRef(ElementRef.Kind.EXTERNAL, null, name, name) : ElementRef.application(name);
    }

    private static ExportedModel model(final StateSnapshotService.State state, final String application) {
        return state.snapshot().application(application).map(LoadedApplication::model).orElse(null);
    }

    /**
     * The differences found so far, one per element.
     */
    private static final class Differences {

        private final Map<String, Difference> byElement = new LinkedHashMap<>();

        Difference of(final ElementRef ref, final String change) {
            final Difference difference = byElement.computeIfAbsent(ref.kind() + "|" + ref.application() + "|"
                + ref.id(), key -> new Difference(ref, change));
            if (!CHANGED.equals(change)) {
                difference.change = change;
            }
            return difference;
        }

        List<View.Difference> list() {
            return byElement.values().stream().map(Difference::view).toList();
        }
    }

    /**
     * A difference while it is collected.
     */
    private static final class Difference {

        private final ElementRef ref;
        private String change;
        private final Set<String> kinds = new TreeSet<>();
        private final Set<ElementRef> added = new LinkedHashSet<>();
        private final Set<ElementRef> removed = new LinkedHashSet<>();
        private final List<String> details = new ArrayList<>();

        Difference(final ElementRef ref, final String change) {
            this.ref = ref;
            this.change = change;
        }

        View.Difference view() {
            return new View.Difference(ref, change, List.copyOf(kinds), List.copyOf(added), List.copyOf(removed),
                List.copyOf(details));
        }
    }
}
