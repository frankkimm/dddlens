package de.kimmlingen.dddlens.domain.module;

import java.util.Objects;

/**
 * How many types with a role of a module belong to a layer.
 *
 * @param layer   the layer
 * @param count   the number of types
 * @param percent their share of the types with a role of the module, rounded
 */
public record LayerShare(ModuleLayer layer, int count, int percent) {

    /**
     * Validates the components.
     *
     * @param layer   layer; required
     * @param count   number, not negative
     * @param percent share, 0 to 100
     */
    public LayerShare {
        Objects.requireNonNull(layer, "layer");
        if (count < 0 || percent < 0 || percent > 100) {
            throw new IllegalArgumentException("Invalid share: " + count + " types, " + percent + " %");
        }
    }
}
