package de.kimmlingen.dddlens.domain.model;

import java.util.Arrays;
import java.util.Objects;

/**
 * Assigns the types below a package pattern to a layer.
 *
 * @param pattern absolute package pattern
 * @param layer   the layer
 */
public record LayerRule(PackagePattern pattern, Layer layer) {

    /**
     * Validates the components.
     *
     * @param pattern pattern; must not be {@code null}
     * @param layer   layer; must not be {@code null}
     */
    public LayerRule {
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(layer, "layer");
    }

    /**
     * Returns how specific the pattern is: the number of its fixed package segments.
     *
     * @return the number of segments that are not {@code ..}
     */
    public int specificity() {
        return (int) Arrays.stream(pattern.expression().split("\\.")).filter(segment -> !segment.isEmpty()).count();
    }

    /**
     * Tells whether a package lies below the pattern.
     *
     * @param packageName package name
     * @return {@code true} if the pattern matches
     */
    public boolean matches(final String packageName) {
        return pattern.matches(packageName);
    }
}
