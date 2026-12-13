package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.diff.SystemDiff.ConceptLinkChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ContextRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.InterfaceRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ParticipantChange;
import de.kimmlingen.dddlens.domain.deployment.DeploymentComparison;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Compares two system overviews: which applications and external systems were added or removed or changed their
 * state, which connections between them were added or removed, and which relationships of the context map were
 * added, removed or got another kind. A connection is identified by its ends, interface and client; a relationship
 * by its ends.
 */
public final class SystemDiffService {

    /**
     * Compares two overviews.
     *
     * @param from the older state
     * @param to   the newer state
     * @return the changes
     */
    public SystemDiff compare(final ExportedSystem from, final ExportedSystem to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return new SystemDiff(from.label(), to.label(), participants(from, to), interfaceRelations(from, to),
            contextRelations(from, to), conceptLinks(from, to), DeploymentComparison.compareStates(
                from.deployment().model(), to.deployment().model()));
    }

    private static List<ParticipantChange> participants(final ExportedSystem from, final ExportedSystem to) {
        final Map<String, Participant> before = new TreeMap<>();
        from.participants().forEach(participant -> before.put(participant.name(), participant));
        final Map<String, Participant> after = new TreeMap<>();
        to.participants().forEach(participant -> after.put(participant.name(), participant));
        final TreeSet<String> names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        final List<ParticipantChange> changes = new ArrayList<>();
        for (final String name : names) {
            final Participant old = before.get(name);
            final Participant now = after.get(name);
            if (!Objects.equals(old, now)) {
                changes.add(new ParticipantChange(name, old, now));
            }
        }
        return changes;
    }

    private static List<InterfaceRelationChange> interfaceRelations(final ExportedSystem from,
            final ExportedSystem to) {
        final Map<InterfaceLink, InterfaceLink> before = new TreeMap<>();
        from.interfaceRelations().forEach(link -> before.putIfAbsent(link.key(), link));
        final Map<InterfaceLink, InterfaceLink> after = new TreeMap<>();
        to.interfaceRelations().forEach(link -> after.putIfAbsent(link.key(), link));
        final List<InterfaceRelationChange> changes = new ArrayList<>();
        before.forEach((key, link) -> {
            if (!after.containsKey(key)) {
                changes.add(new InterfaceRelationChange(false, link));
            }
        });
        after.forEach((key, link) -> {
            if (!before.containsKey(key)) {
                changes.add(new InterfaceRelationChange(true, link));
            }
        });
        return changes;
    }

    private static List<ConceptLinkChange> conceptLinks(final ExportedSystem from, final ExportedSystem to) {
        final List<ConceptLinkChange> changes = new ArrayList<>();
        from.conceptLinks().stream().filter(link -> !to.conceptLinks().contains(link))
            .forEach(link -> changes.add(new ConceptLinkChange(false, link)));
        to.conceptLinks().stream().filter(link -> !from.conceptLinks().contains(link))
            .forEach(link -> changes.add(new ConceptLinkChange(true, link)));
        return changes;
    }

    private static List<ContextRelationChange> contextRelations(final ExportedSystem from, final ExportedSystem to) {
        final Map<ContextLink, ContextLink> before = new TreeMap<>();
        from.contextRelations().forEach(link -> before.putIfAbsent(link, link));
        final Map<ContextLink, ContextLink> after = new TreeMap<>();
        to.contextRelations().forEach(link -> after.putIfAbsent(link, link));
        final TreeSet<ContextLink> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        final List<ContextRelationChange> changes = new ArrayList<>();
        for (final ContextLink key : keys) {
            final ContextLink old = before.get(key);
            final ContextLink now = after.get(key);
            if (old == null || now == null || !Objects.equals(old.kind(), now.kind())
                || !old.kindOrigin().equals(now.kindOrigin())) {
                changes.add(new ContextRelationChange(old, now));
            }
        }
        return changes;
    }
}
