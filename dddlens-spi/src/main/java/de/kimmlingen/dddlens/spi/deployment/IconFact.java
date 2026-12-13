package de.kimmlingen.dddlens.spi.deployment;

import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import java.util.Objects;

/**
 * The icon of a kind of resource an extension provides.
 *
 * @param kind     the kind as written in manifests
 * @param origin   an official icon of the kind, or one of the extension's own in the same style
 * @param svg      the icon with its short label
 * @param svgSmall the icon without label
 * @param sprite   the icon as a PlantUML sprite
 */
public record IconFact(String kind, ResourceIcon.Origin origin, String svg, String svgSmall, String sprite) {

    /**
     * Validates.
     *
     * @param kind     not blank
     * @param origin   not {@code null}
     * @param svg      not {@code null}
     * @param svgSmall svg or {@code null}
     * @param sprite   sprite or {@code null}
     */
    public IconFact {
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("an icon needs a kind");
        }
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(svg, "svg");
    }
}
