package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What the overview page of a system is built from.
 *
 * @param id           file name of the page without extension
 * @param header       where the page comes from
 * @param system       the system model of the workspace
 * @param applications the applications of the workspace with the state of their run
 * @param unused       interfaces without a known consumer
 * @param contextMap   identifier of the context map of the system; {@code null} if none was drawn
 * @param components   identifier of the components of the system; {@code null} if none was drawn
 * @param sections     the sections to write
 * @param contractChannels identifier of the diagram per contract channel ({@code specification#channel}), only for
 *                     those drawn, in the order of the descriptions
 * @param processMap   identifier of the process map of the system; {@code null} if none was drawn
 */
public record SystemPageInput(String id, PageHeader header, SystemModel system, List<ApplicationEntry> applications,
        List<UnusedInterface> unused, String contextMap, String components, Set<SectionId> sections,
        Map<String, String> contractChannels, String processMap) {

    /**
     * Validates the components and copies the lists.
     *
     * @param id           file name; required
     * @param header       origin; required
     * @param system       system model; required
     * @param applications applications or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param contextMap   diagram or {@code null}
     * @param components   diagram or {@code null}
     * @param sections     sections or {@code null} for all
     * @param contractChannels diagrams of the contract channels; {@code null} becomes empty
     * @param processMap   diagram or {@code null}
     */
    public SystemPageInput {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(header, "header");
        Objects.requireNonNull(system, "system");
        applications = applications == null ? List.of() : List.copyOf(applications);
        unused = unused == null ? List.of() : List.copyOf(unused);
        sections = sections == null ? EnumSet.allOf(SectionId.class) : Set.copyOf(sections);
        contractChannels = contractChannels == null ? Map.of()
            : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(contractChannels));
    }

    /**
     * Creates the input without process map.
     *
     * @param id           file name; required
     * @param header       origin; required
     * @param system       system model; required
     * @param applications applications or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param contextMap   diagram or {@code null}
     * @param components   diagram or {@code null}
     * @param sections     sections or {@code null} for all
     * @param contractChannels diagrams of the contract channels or {@code null}
     */
    public SystemPageInput(final String id, final PageHeader header, final SystemModel system,
            final List<ApplicationEntry> applications, final List<UnusedInterface> unused, final String contextMap,
            final String components, final Set<SectionId> sections, final Map<String, String> contractChannels) {
        this(id, header, system, applications, unused, contextMap, components, sections, contractChannels, null);
    }

    /**
     * Creates the input without diagrams of contract channels.
     *
     * @param id           file name; required
     * @param header       origin; required
     * @param system       system model; required
     * @param applications applications or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param contextMap   diagram or {@code null}
     * @param components   diagram or {@code null}
     * @param sections     sections or {@code null} for all
     */
    public SystemPageInput(final String id, final PageHeader header, final SystemModel system,
            final List<ApplicationEntry> applications, final List<UnusedInterface> unused, final String contextMap,
            final String components, final Set<SectionId> sections) {
        this(id, header, system, applications, unused, contextMap, components, sections, null);
    }

    /**
     * An application of the workspace and the state of its run.
     *
     * @param name    its name
     * @param version its version; {@code null} if unknown
     * @param page    identifier of its page; {@code null} if it has none
     * @param failure why its run failed; {@code null} if it was documented
     */
    public record ApplicationEntry(String name, String version, String page, String failure) {

        /**
         * Validates the name.
         *
         * @param name    name; required
         * @param version version or {@code null}
         * @param page    page or {@code null}
         * @param failure failure or {@code null}
         */
        public ApplicationEntry {
            Objects.requireNonNull(name, "name");
        }
    }
}
