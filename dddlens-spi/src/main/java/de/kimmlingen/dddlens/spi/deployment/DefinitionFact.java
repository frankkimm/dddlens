package de.kimmlingen.dddlens.spi.deployment;

import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import java.util.List;
import java.util.Objects;

/**
 * A definition of a delivery as an extension reads it from a file.
 *
 * @param name        name of the definition
 * @param kind        single, generated from a template or a folder of further definitions
 * @param sources     the sources in their order, with references between sources resolved to repository and path
 * @param namespace   target namespace; {@code null} if not given
 * @param cluster     target cluster; {@code null} if not given
 * @param releaseName name the resources are rendered with; {@code null} for the name
 * @param file        path of the file inside the repository
 * @param line        line in the file, 1-based; 0 if unknown
 */
public record DefinitionFact(String name, DeliveryDefinition.Kind kind, List<DeliveryDefinition.Source> sources,
        String namespace, String cluster, String releaseName, String file, int line) {

    /**
     * Validates and copies.
     *
     * @param name        not blank
     * @param kind        not {@code null}
     * @param sources     {@code null} becomes empty
     * @param namespace   namespace or {@code null}
     * @param cluster     cluster or {@code null}
     * @param releaseName release name or {@code null}
     * @param file        not {@code null}
     * @param line        not negative
     */
    public DefinitionFact {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a definition needs a name");
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(file, "file");
        sources = sources == null ? List.of() : List.copyOf(sources);
        if (line < 0) {
            throw new IllegalArgumentException("line must not be negative");
        }
    }
}
