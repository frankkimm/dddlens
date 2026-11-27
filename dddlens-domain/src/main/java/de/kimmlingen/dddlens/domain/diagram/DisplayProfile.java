package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Display options in effect for one diagram. The legend and the footer with the versions are independent: switching
 * off the legend also removes the explanation of the abbreviations, but not the footer.
 *
 * @param legend       show the legend
 * @param legendLayout arrangement of the sections of the legend
 * @param fields       show the fields in the class boxes
 * @param methods      show the methods in the class boxes
 * @param layout       layout of a domain diagram, one of {@link #LAYOUTS}
 * @param origin       abbreviation of layer and module in front of the class names
 * @param versions     versions in the footer
 */
public record DisplayProfile(boolean legend, LegendLayout legendLayout, boolean fields, boolean methods,
        String layout, OriginDisplay origin, VersionDisplay versions) {

    /** Layout with the ranks from top to bottom. */
    public static final String TOP_DOWN = "TOP_DOWN";

    /** Layout with the model frames on the left. */
    public static final String AGGREGATES_LEFT = "AGGREGATES_LEFT";

    /** Allowed layouts. */
    public static final List<String> LAYOUTS = List.of(TOP_DOWN, AGGREGATES_LEFT);

    /** Values without any configuration. */
    public static final DisplayProfile DEFAULTS = new DisplayProfile(true, LegendLayout.HORIZONTAL, true, true,
        TOP_DOWN, OriginDisplay.BOTH, VersionDisplay.BOTH);

    /**
     * Values of the domain overview without any configuration: only the class names, because the overview shows how
     * the parts hang together and the diagrams per aggregate or area show the members.
     */
    public static final DisplayProfile OVERVIEW_DEFAULTS = new DisplayProfile(true, LegendLayout.HORIZONTAL, false,
        false, TOP_DOWN, OriginDisplay.BOTH, VersionDisplay.BOTH);

    /**
     * Validates the components.
     *
     * @param legend       legend
     * @param legendLayout arrangement of the legend; must not be {@code null}
     * @param fields       fields
     * @param methods      methods
     * @param layout       layout; must not be {@code null}
     * @param origin       origin; must not be {@code null}
     * @param versions     versions; must not be {@code null}
     */
    public DisplayProfile {
        Objects.requireNonNull(legendLayout, "legendLayout");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(versions, "versions");
    }

    /**
     * Tells whether the layout places the model frames on the left.
     *
     * @return {@code true} for {@link #AGGREGATES_LEFT}, ignoring case
     */
    public boolean aggregatesLeft() {
        return AGGREGATES_LEFT.equalsIgnoreCase(layout);
    }

    /**
     * Finds an allowed layout.
     *
     * @param value layout, case is ignored
     * @return the layout in upper case
     * @throws IllegalArgumentException for an unknown layout
     */
    public static String layoutOf(final String value) {
        final String layout = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!LAYOUTS.contains(layout)) {
            throw new IllegalArgumentException(Choices.unknown(value, LAYOUTS));
        }
        return layout;
    }
}
