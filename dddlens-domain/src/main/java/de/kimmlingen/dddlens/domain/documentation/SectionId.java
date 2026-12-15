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
    SYSTEM_FINDINGS,
    /** BPMN processes of the application with their steps and the code performing them. */
    PROCESSES,
    /** Processes of the system with the applications taking part. */
    PROCESS_MAP,
    /** Environments, workloads and access of the application. */
    DEPLOYMENT,
    /** Configuration properties per environment of the application. */
    ENVIRONMENT_PROPERTIES,
    /** Environment matrix, reachability and network rules of the system; chosen together with {@link #DEPLOYMENT}. */
    SYSTEM_DEPLOYMENT,
    /** Software catalogue of the system. */
    CATALOG,
    /** Specifications of HTTP operations as contracts of the system: providers, users and deviations. */
    API_CONTRACTS;

    // Sections planned for 0.3.0. They are appended after SYSTEM_FINDINGS in this order, so that the existing values
    // keep their place and the features adding them can be merged in either order:
    //   PROCESSES               business processes of the application
    //   PROCESS_MAP             processes of the system with the applications taking part
    //   DEPLOYMENT              environments, workloads and access of the application
    //   ENVIRONMENT_PROPERTIES  configuration properties per environment of the application
    //   SYSTEM_DEPLOYMENT       environment matrix, reachability and network rules of the system
    //   CATALOG                 software catalogue of the system
    // The assemblers place them on the pages as follows:
    //   architecture page  ... PERSISTENCE, PROCESSES, DEPLOYMENT, ENVIRONMENT_PROPERTIES, FINDINGS
    //   system page        ... UNUSED_INTERFACES, PROCESS_MAP, SYSTEM_DEPLOYMENT, CATALOG, SYSTEM_FINDINGS
    // SYSTEM_DEPLOYMENT keeps the anchor "deployment", as SYSTEM_FINDINGS keeps "findings".

    /**
     * Returns the stable anchor, independent of the language, e.g. {@code use-cases}.
     *
     * @return the anchor
     */
    public String anchor() {
        if (this == SYSTEM_FINDINGS) {
            return "findings";
        }
        return this == SYSTEM_DEPLOYMENT ? "deployment" : name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Finds a section by its anchor, as named in the settings.
     *
     * @param anchor the anchor, e.g. {@code use-cases}
     * @return the section, empty if unknown
     */
    public static Optional<SectionId> ofAnchor(final String anchor) {
        return Arrays.stream(values()).filter(id -> id.anchor().equals(anchor) && id != SYSTEM_FINDINGS
            && id != SYSTEM_DEPLOYMENT).findFirst();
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
