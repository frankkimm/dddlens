package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.EnumSet;
import java.util.List;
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
 */
public record SystemPageInput(String id, PageHeader header, SystemModel system, List<ApplicationEntry> applications,
        List<UnusedInterface> unused, String contextMap, String components, Set<SectionId> sections) {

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
     */
    public SystemPageInput {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(header, "header");
        Objects.requireNonNull(system, "system");
        applications = applications == null ? List.of() : List.copyOf(applications);
        unused = unused == null ? List.of() : List.copyOf(unused);
        sections = sections == null ? EnumSet.allOf(SectionId.class) : Set.copyOf(sections);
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
