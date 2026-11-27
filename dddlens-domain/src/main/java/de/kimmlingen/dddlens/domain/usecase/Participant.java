package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * A type in the chain of a use case.
 *
 * @param type  the type
 * @param layer layer of the view the type is shown in
 * @param part  part of the partitioned application the type lies in; {@code null} without partitioning
 * @param reach how the type is reached
 */
public record Participant(TypeRef type, ViewLayer layer, PartRef part, Reach reach) {

    /**
     * Validates the components.
     *
     * @param type  type; required
     * @param layer layer; required
     * @param part  part or {@code null}
     * @param reach reach; required
     */
    public Participant {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(layer, "layer");
        Objects.requireNonNull(reach, "reach");
    }
}
