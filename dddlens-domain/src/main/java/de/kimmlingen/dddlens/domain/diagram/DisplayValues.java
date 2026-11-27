package de.kimmlingen.dddlens.domain.diagram;

import java.util.EnumSet;
import java.util.Set;

/**
 * Display options set on one level of the configuration (all diagrams, one family or one diagram); {@code null}
 * means not set on this level.
 *
 * @param legend       legend on or off
 * @param legendLayout arrangement of the legend
 * @param fields       fields on or off
 * @param methods      methods on or off
 * @param layout       layout of domain diagrams, one of {@link DisplayProfile#LAYOUTS}
 * @param origin       abbreviation of the origin
 * @param versions     versions in the footer
 */
public record DisplayValues(Boolean legend, LegendLayout legendLayout, Boolean fields, Boolean methods,
        String layout, OriginDisplay origin, VersionDisplay versions) {

    /** No option set. */
    public static final DisplayValues EMPTY = new DisplayValues(null, null, null, null, null, null, null);

    /**
     * Normalises the layout.
     *
     * @param legend       legend
     * @param legendLayout arrangement
     * @param fields       fields
     * @param methods      methods
     * @param layout       layout; {@code null} or one of {@link DisplayProfile#LAYOUTS}, case is ignored
     * @param origin       origin
     * @param versions     versions
     * @throws IllegalArgumentException for an unknown layout
     */
    public DisplayValues {
        layout = layout == null ? null : DisplayProfile.layoutOf(layout);
    }

    /**
     * Lays a more specific level over this one.
     *
     * @param specific the more specific level; its set options win
     * @return the combined values
     */
    public DisplayValues overlay(final DisplayValues specific) {
        if (specific == null) {
            return this;
        }
        return new DisplayValues(
            specific.legend != null ? specific.legend : legend,
            specific.legendLayout != null ? specific.legendLayout : legendLayout,
            specific.fields != null ? specific.fields : fields,
            specific.methods != null ? specific.methods : methods,
            specific.layout != null ? specific.layout : layout,
            specific.origin != null ? specific.origin : origin,
            specific.versions != null ? specific.versions : versions);
    }

    /**
     * Returns a copy with another layout.
     *
     * @param newLayout layout, may be {@code null}
     * @return the copy
     */
    public DisplayValues withLayout(final String newLayout) {
        return new DisplayValues(legend, legendLayout, fields, methods, newLayout, origin, versions);
    }

    /**
     * Applies the set options to a profile.
     *
     * @param base profile with the values of the less specific levels
     * @return the profile with the options of this level
     */
    public DisplayProfile applyTo(final DisplayProfile base) {
        return new DisplayProfile(
            legend != null ? legend : base.legend(),
            legendLayout != null ? legendLayout : base.legendLayout(),
            fields != null ? fields : base.fields(),
            methods != null ? methods : base.methods(),
            layout != null ? layout : base.layout(),
            origin != null ? origin : base.origin(),
            versions != null ? versions : base.versions());
    }

    /**
     * Returns the options set on this level.
     *
     * @return the options
     */
    public Set<DisplayOption> options() {
        final Set<DisplayOption> options = EnumSet.noneOf(DisplayOption.class);
        add(options, legend, DisplayOption.LEGEND);
        add(options, legendLayout, DisplayOption.LEGEND_LAYOUT);
        add(options, fields, DisplayOption.FIELDS);
        add(options, methods, DisplayOption.METHODS);
        add(options, layout, DisplayOption.LAYOUT);
        add(options, origin, DisplayOption.ORIGIN);
        add(options, versions, DisplayOption.VERSIONS);
        return options;
    }

    /**
     * Tells whether no option is set.
     *
     * @return {@code true} if all options are {@code null}
     */
    public boolean isEmpty() {
        return options().isEmpty();
    }

    private static void add(final Set<DisplayOption> options, final Object value, final DisplayOption option) {
        if (value != null) {
            options.add(option);
        }
    }
}
