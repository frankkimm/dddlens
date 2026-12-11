package de.kimmlingen.dddlens.application.workspace.port.in;

/**
 * Compiles the sources of a project that is not built, so that a goal inside a Maven build can analyse it.
 */
public interface CompileSourcesUseCase {

    /**
     * Compiles the sources of the analysed modules into a temporary folder.
     *
     * @param command modules, class path and name of the project
     * @return the input of the analysis; closing it removes the temporary folder
     */
    CompiledInput execute(CompileSourcesCommand command);
}
