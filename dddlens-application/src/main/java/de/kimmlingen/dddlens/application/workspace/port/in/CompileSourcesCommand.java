package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * What to compile for a goal.
 *
 * @param analysed       modules whose classes are analysed
 * @param analysedEntries further class directories or archives that are analysed as they are
 * @param classpath      archives and class directories of the dependencies
 * @param name           name of the project, for footer and export
 * @param version        version of the project
 * @param reason         why the sources are compiled, for reports and exports
 */
public record CompileSourcesCommand(List<ProjectModule> analysed, List<Path> analysedEntries, List<Path> classpath,
        String name, String version, String reason) {

    /**
     * Copies the lists.
     *
     * @param analysed        at least one module
     * @param analysedEntries entries or {@code null}
     * @param classpath       class path or {@code null}
     * @param name            name; required
     * @param version         version or {@code null}
     * @param reason          reason; required
     */
    public CompileSourcesCommand {
        if (analysed == null || analysed.isEmpty()) {
            throw new IllegalArgumentException("at least one module to compile");
        }
        analysed = List.copyOf(analysed);
        analysedEntries = analysedEntries == null ? List.of() : List.copyOf(analysedEntries);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(reason, "reason");
    }
}
