package de.kimmlingen.dddlens.spi.deployment;

import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import java.util.List;
import java.util.Objects;

/**
 * What an extension understands a rendered resource to mean.
 *
 * @param concept    the neutral concept
 * @param references the resources it refers to, as kind and name, e.g. {@code ConfigMap/order}
 */
public record ConceptFact(ResourceConcept concept, List<String> references) {

    /**
     * Validates and copies.
     *
     * @param concept    not {@code null}
     * @param references {@code null} becomes empty
     */
    public ConceptFact {
        Objects.requireNonNull(concept, "concept");
        references = references == null ? List.of() : List.copyOf(references);
    }
}
