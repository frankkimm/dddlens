package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Result of compiling the sources of the analysed modules.
 *
 * @param classDirectories one class directory per analysed module, in the order of the modules, each of the form
 *                         {@code <folder>/<module folder>/target/classes} so that the module name follows from the path
 * @param report           what compiling showed
 */
public record CompiledSources(List<Path> classDirectories, SourceReport report) {

    /**
     * Copies the list.
     *
     * @param classDirectories directories; {@code null} becomes empty
     * @param report           report; required
     */
    public CompiledSources {
        classDirectories = classDirectories == null ? List.of() : List.copyOf(classDirectories);
        Objects.requireNonNull(report, "report");
    }
}
