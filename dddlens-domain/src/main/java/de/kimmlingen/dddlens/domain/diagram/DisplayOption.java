package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Display option of a diagram with its key in the configuration and the families of diagrams it applies to. A new
 * option is added here, to {@link DisplayValues} and to {@link DisplayProfile}; the inheritance over the levels stays
 * the same.
 */
public enum DisplayOption {
    /** Legend on or off. */
    LEGEND("legend", EnumSet.allOf(DiagramFamily.class)),
    /** Arrangement of the sections of the legend. */
    LEGEND_LAYOUT("legendLayout", EnumSet.allOf(DiagramFamily.class)),
    /** Fields in the class boxes. */
    FIELDS("fields", EnumSet.of(DiagramFamily.DOMAIN, DiagramFamily.ADAPTERS)),
    /** Methods in the class boxes. */
    METHODS("methods", EnumSet.of(DiagramFamily.DOMAIN, DiagramFamily.ADAPTERS)),
    /** Layout of a domain diagram. */
    LAYOUT("layout", EnumSet.of(DiagramFamily.DOMAIN)),
    /** Abbreviation of layer and module in front of the class names. */
    ORIGIN("origin", EnumSet.allOf(DiagramFamily.class)),
    /** Versions in the footer. */
    VERSIONS("versions", EnumSet.allOf(DiagramFamily.class));

    private final String key;

    private final Set<DiagramFamily> families;

    DisplayOption(final String key, final Set<DiagramFamily> families) {
        this.key = key;
        this.families = families;
    }

    /**
     * Returns the key in the configuration.
     *
     * @return the key, e.g. {@code legendLayout}
     */
    public String key() {
        return key;
    }

    /**
     * Returns the families of diagrams the option applies to.
     *
     * @return the families
     */
    public Set<DiagramFamily> families() {
        return EnumSet.copyOf(families);
    }

    /**
     * Tells whether the option applies to a family.
     *
     * @param family the family
     * @return {@code true} if diagrams of the family have the feature
     */
    public boolean appliesTo(final DiagramFamily family) {
        return families.contains(family);
    }

    /**
     * Returns the keys of all options.
     *
     * @return the keys in declaration order
     */
    public static List<String> keys() {
        return Arrays.stream(values()).map(DisplayOption::key).toList();
    }
}
