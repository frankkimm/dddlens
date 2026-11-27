package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Suggests {@link RelationKind#ANTICORRUPTION_LAYER}: no model of the used interface appears in the signatures of
 * the ports the outbound adapter implements, so the adapter translates the model of the partner into the own one.
 * The rule needs the ports in the model; without them it suggests nothing.
 */
public final class AnticorruptionLayerRule implements RelationKindRule {

    /** Name of the rule in reports. */
    public static final String NAME = "anticorruption-layer";

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<KindSuggestion> suggest(final UsedInterface client, final ArchitectureModel model) {
        final Optional<OutboundAdapterInfo> adapter = PortSignatures.adapter(client, model);
        if (adapter.isEmpty()) {
            return Optional.empty();
        }
        final List<TypeInfo> ports = PortSignatures.ports(adapter.get(), model);
        if (ports.isEmpty() || client.models().isEmpty()
            || !PortSignatures.modelUses(client, ports).isEmpty()) {
            return Optional.empty();
        }
        final List<String> evidence = new ArrayList<>();
        evidence.add("models of " + client.client().simpleName() + " do not appear in "
            + String.join(", ", ports.stream().map(port -> port.type().simpleName()).sorted().toList()));
        adapter.get().collaborators().stream().filter(MapperUse.class::isInstance).map(MapperUse.class::cast)
            .map(mapper -> adapter.get().type().simpleName() + " translates with " + mapper.mapper().simpleName())
            .sorted().forEach(evidence::add);
        return Optional.of(new KindSuggestion(RelationKind.ANTICORRUPTION_LAYER, NAME, evidence));
    }
}
