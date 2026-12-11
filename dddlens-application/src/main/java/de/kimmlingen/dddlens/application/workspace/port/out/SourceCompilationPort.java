package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import java.nio.file.Path;
import java.util.List;

/**
 * Compiles the sources of modules into class directories, also when types are missing, so that the readers of
 * class files see a project that was never built.
 */
public interface SourceCompilationPort {

    /**
     * Compiles the analysed modules; supporting modules only resolve types and are not written.
     *
     * @param analysed        modules whose classes are analysed
     * @param supporting      further modules of the project that the analysed ones use; their classes are used if
     *                        they exist, otherwise their sources
     * @param classpath       archives of dependencies outside the project
     * @param targetDirectory empty folder below which one class directory per analysed module is written
     * @return the class directories and what compiling showed
     */
    CompiledSources compile(List<ProjectModule> analysed, List<ProjectModule> supporting, List<Path> classpath,
        Path targetDirectory);
}
