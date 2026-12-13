package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the code of a performer of a process step reaches in its application: the types it depends on, directly or
 * through further types, the implementations of the interfaces among them and the clients the outbound adapters use;
 * and the channels these types send on.
 */
public final class PerformerReach {

    private PerformerReach() {
    }

    /**
     * Returns the types the code of a performer reaches, the performer included.
     *
     * @param model     the model of the application of the performer; {@code null} reaches only the performer
     * @param performer the performing class
     * @return the reached types
     */
    public static Set<TypeRef> types(final ArchitectureModel model, final TypeRef performer) {
        final Set<TypeRef> seen = new HashSet<>(List.of(performer));
        if (model == null) {
            return seen;
        }
        final Map<TypeRef, List<TypeRef>> next = new LinkedHashMap<>();
        for (final Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.IMPLEMENTS) {
                next.computeIfAbsent(relation.to(), ignored -> new ArrayList<>()).add(relation.from());
            } else {
                next.computeIfAbsent(relation.from(), ignored -> new ArrayList<>()).add(relation.to());
            }
        }
        if (model.adapters() != null) {
            for (final OutboundAdapterInfo adapter : model.adapters().outbound()) {
                // the adapter of a port counts also when its package lies outside the scope of the model
                adapter.ports().forEach(port -> next.computeIfAbsent(port, ignored -> new ArrayList<>()).add(
                    adapter.type()));
                adapter.collaborators().stream().filter(OutboundAdapterInfo.ClientUse.class::isInstance)
                    .map(OutboundAdapterInfo.ClientUse.class::cast).forEach(use -> next.computeIfAbsent(
                        adapter.type(), ignored -> new ArrayList<>()).add(use.client()));
            }
        }
        final Deque<TypeRef> open = new ArrayDeque<>(List.of(performer));
        while (!open.isEmpty()) {
            next.getOrDefault(open.pop(), List.of()).stream().filter(seen::add).forEach(open::add);
        }
        return seen;
    }

    /**
     * Returns the named channels the reached types send on.
     *
     * @param model the model of the application
     * @param types the reached types
     * @return the channels, in the order of the model
     */
    public static List<MessageChannel> sent(final ArchitectureModel model, final Set<TypeRef> types) {
        if (model == null || model.adapters() == null) {
            return List.of();
        }
        return model.adapters().channels().stream().filter(channel -> channel.flow() == MessageChannel.Flow.OUT
            && channel.named() && types.contains(channel.type())).toList();
    }
}
