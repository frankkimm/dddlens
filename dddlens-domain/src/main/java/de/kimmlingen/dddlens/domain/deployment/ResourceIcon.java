package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Objects;

/**
 * The icon of a kind of resource, the same in every output.
 *
 * @param kind     the kind, e.g. {@code Deployment}
 * @param origin   an official icon of the kind, or one of our own in the same style
 * @param svg      the icon with its short label, for cards
 * @param svgSmall the icon without label, for tables and frames
 * @param sprite   the icon as a PlantUML sprite, defined as {@code $<spriteName>}
 */
public record ResourceIcon(String kind, Origin origin, String svg, String svgSmall, String sprite) {

    /**
     * Kinds that are no rendered resources but parts of every tree of resources: the definition, the chart, the files
     * of values, the namespace and the stand-in for a kind without icon.
     */
    public static final List<String> SOURCE_KINDS = List.of("Application", "ApplicationSet",
        "Chart", "Values", "Namespace", "Resource");

    /**
     * Validates.
     *
     * @param kind     not blank
     * @param origin   not {@code null}
     * @param svg      not {@code null}
     * @param svgSmall {@code null} becomes the icon with label
     * @param sprite   {@code null} becomes empty
     */
    public ResourceIcon {
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("an icon needs a kind");
        }
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(svg, "svg");
        svgSmall = svgSmall == null ? svg : svgSmall;
        sprite = sprite == null ? "" : sprite;
    }

    /**
     * Name of the sprite in PlantUML, e.g. {@code res_deployment}.
     *
     * @return the name
     */
    public String spriteName() {
        return "res_" + kind.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "_");
    }

    /** Where an icon comes from. */
    public enum Origin {

        /** The official icon of the kind. */
        OFFICIAL,

        /** An icon of our own in the style of the official ones. */
        OWN
    }
}
