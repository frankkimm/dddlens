package de.kimmlingen.dddlens.domain.documentation;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * The sections of the pages, in their fixed order: first those of an architecture page, then those of the overview
 * page of a system.
 */
public enum SectionId {

    /** Key figures of the application. */
    OVERVIEW,
    /** Parts of a partitioned application with their context map. */
    PARTS,
    /** The Maven modules with their layers and dependencies; only with at least two analysed modules. */
    MODULES,
    /** Aggregates, services, events. */
    DOMAIN,
    /** Use cases with their views. */
    USE_CASES,
    /** Inbound and outbound ports with their adapters. */
    PORTS_AND_ADAPTERS,
    /** Offered and used interfaces and channels. */
    INTERFACES,
    /** Tables and database. */
    PERSISTENCE,
    /** Findings of the run. */
    FINDINGS,
    /** Context map and components of the system. */
    CONTEXT,
    /** Systems of the overview. */
    SYSTEMS,
    /** Relations between the systems. */
    RELATIONS,
    /** Analysed applications with links to their pages. */
    APPLICATIONS,
    /** Interfaces without a known consumer. */
    UNUSED_INTERFACES,
    /** Findings of the system overview. */
    SYSTEM_FINDINGS;

    /**
     * Returns the stable anchor, independent of the language, e.g. {@code use-cases}.
     *
     * @return the anchor
     */
    public String anchor() {
        return this == SYSTEM_FINDINGS ? "findings" : name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Finds a section by its anchor, as named in the settings.
     *
     * @param anchor the anchor, e.g. {@code use-cases}
     * @return the section, empty if unknown
     */
    public static Optional<SectionId> ofAnchor(final String anchor) {
        return Arrays.stream(values()).filter(id -> id.anchor().equals(anchor) && id != SYSTEM_FINDINGS).findFirst();
    }

    /**
     * Returns the key of the heading.
     *
     * @return the text key
     */
    public TextKey title() {
        return TextKey.valueOf("SECTION_" + name());
    }
}
