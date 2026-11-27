package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.Optional;

/**
 * Rule that suggests the kind of a relationship from signs in the code of the using application. Further rules can
 * be added without changing the assembler.
 */
public interface RelationKindRule {

    /**
     * Suggests a kind for the relationship a client establishes.
     *
     * @param client client of the using application
     * @param model  architecture model of the using application
     * @return the suggestion, if the rule applies
     */
    Optional<KindSuggestion> suggest(UsedInterface client, ArchitectureModel model);
}
