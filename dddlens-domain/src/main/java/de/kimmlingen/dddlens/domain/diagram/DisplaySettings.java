package de.kimmlingen.dddlens.domain.diagram;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Display options on three levels: all diagrams, one family of diagrams and one diagram by its identifier. For every
 * option of a diagram the most specific level wins; without any setting the default of {@link DisplayProfile}
 * applies.
 *
 * <p>
 * An option that does not apply to a family (e.g. fields in sequence diagrams) is allowed for all diagrams, where it
 * has no effect there, but it is a violation when set for that family or for a diagram of that family.
 * </p>
 *
 * @param all      options for all diagrams
 * @param families options per family
 * @param diagrams options per diagram identifier
 */
public record DisplaySettings(DisplayValues all, Map<DiagramFamily, DisplayValues> families,
        SortedMap<String, DisplayValues> diagrams) {

    /** No option set: every diagram gets {@link DisplayProfile#DEFAULTS}. */
    public static final DisplaySettings NONE = new DisplaySettings(null, null, null);

    /**
     * Copies the maps.
     *
     * @param all      options for all diagrams; {@code null} becomes empty
     * @param families options per family; {@code null} becomes empty
     * @param diagrams options per diagram; {@code null} becomes empty
     */
    public DisplaySettings {
        all = all == null ? DisplayValues.EMPTY : all;
        final Map<DiagramFamily, DisplayValues> byFamily = new EnumMap<>(DiagramFamily.class);
        if (families != null) {
            byFamily.putAll(families);
        }
        families = Collections.unmodifiableMap(byFamily);
        diagrams = Collections.unmodifiableSortedMap(diagrams == null ? new TreeMap<>() : new TreeMap<>(diagrams));
    }

    /**
     * Returns the options in effect for a diagram.
     *
     * @param spec the diagram
     * @return the profile
     */
    public DisplayProfile profileFor(final DiagramSpec spec) {
        final DiagramFamily family = DiagramFamily.of(spec.kind());
        final DisplayProfile defaults = spec.kind() == DiagramKind.DOMAIN_OVERVIEW
            || spec.kind() == DiagramKind.DOMAIN_MODEL ? DisplayProfile.OVERVIEW_DEFAULTS
            : DisplayProfile.DEFAULTS;
        return all.overlay(families.get(family)).overlay(diagrams.get(spec.id())).applyTo(defaults);
    }

    /**
     * Returns the options set for a family or a diagram although they do not apply to it.
     *
     * @param specs the diagrams of the run; options of unknown identifiers are not checked
     * @return one message per violation, e.g. {@code display.adapters.layout: ...}; empty if there is none
     */
    public List<String> violations(final Collection<DiagramSpec> specs) {
        final List<String> violations = new ArrayList<>();
        families.forEach((family, values) -> check("display." + family.fileName(), family, values, violations));
        final Map<String, DiagramFamily> known = specs.stream()
            .collect(Collectors.toMap(DiagramSpec::id, spec -> DiagramFamily.of(spec.kind()), (a, b) -> a));
        diagrams.forEach((id, values) -> {
            final DiagramFamily family = known.get(id);
            if (family != null) {
                check("display.diagrams." + id, family, values, violations);
            }
        });
        return violations;
    }

    /**
     * Returns the identifiers of diagram settings that match no diagram of the run.
     *
     * @param specs the diagrams of the run
     * @return the identifiers, sorted
     */
    public Set<String> unknownDiagrams(final Collection<DiagramSpec> specs) {
        final Set<String> unknown = new TreeSet<>(diagrams.keySet());
        specs.forEach(spec -> unknown.remove(spec.id()));
        return unknown;
    }

    /**
     * Returns these settings with another layout for all diagrams, unless one is already set.
     *
     * @param layout default layout of all domain diagrams, e.g. of an older form of the configuration
     * @return the settings
     */
    public DisplaySettings withDefaultLayout(final String layout) {
        Objects.requireNonNull(layout, "layout");
        return all.layout() != null ? this : new DisplaySettings(all.withLayout(layout), families, diagrams);
    }

    private static void check(final String path, final DiagramFamily family, final DisplayValues values,
            final List<String> violations) {
        for (final DisplayOption option : values.options()) {
            if (!option.appliesTo(family)) {
                violations.add(path + "." + option.key() + ": the option " + option.key() + " does not apply to "
                    + family.fileName() + " diagrams; it applies to "
                    + option.families().stream().map(DiagramFamily::fileName).collect(Collectors.joining(", "))
                    + ".");
            }
        }
    }
}
