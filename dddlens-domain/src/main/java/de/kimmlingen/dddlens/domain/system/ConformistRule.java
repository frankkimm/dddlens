package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.List;
import java.util.Optional;

/**
 * Suggests {@link RelationKind#CONFORMIST}: models of the used interface appear in the signatures of the ports the
 * outbound adapter implements, so the application adopts the model of its partner.
 */
public final class ConformistRule implements RelationKindRule {

    /** Name of the rule in reports. */
    public static final String NAME = "conformist";

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<KindSuggestion> suggest(final UsedInterface client, final ArchitectureModel model) {
        return PortSignatures.adapter(client, model).flatMap(adapter -> {
            final List<String> uses = PortSignatures.modelUses(client, PortSignatures.ports(adapter, model));
            return uses.isEmpty() ? Optional.empty()
                : Optional.of(new KindSuggestion(RelationKind.CONFORMIST, NAME, uses));
        });
    }
}
