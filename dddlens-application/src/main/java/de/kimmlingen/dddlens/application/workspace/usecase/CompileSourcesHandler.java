package de.kimmlingen.dddlens.application.workspace.usecase;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.port.in.CompileSourcesCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.CompileSourcesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.CompiledInput;
import de.kimmlingen.dddlens.application.workspace.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.application.workspace.service.ProjectInputService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Compiles the sources of a project for a goal into a temporary folder.
 */
public class CompileSourcesHandler implements CompileSourcesUseCase {

    private final SourceCompilationPort compilationPort;

    /**
     * Creates the handler.
     *
     * @param compilationPort compiler of sources
     */
    public CompileSourcesHandler(final SourceCompilationPort compilationPort) {
        this.compilationPort = Objects.requireNonNull(compilationPort, "compilationPort");
    }

    /** {@inheritDoc}. */
    @Override
    public CompiledInput execute(final CompileSourcesCommand command) {
        final Path folder;
        try {
            folder = Files.createTempDirectory("dddlens-sources-");
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.COMPILATION_FAILED,
                "cannot create a temporary folder: " + e.getMessage(), e);
        }
        final CompiledSources compiled;
        try {
            compiled = compilationPort.compile(command.analysed(), List.of(), command.classpath(), folder);
        } catch (final RuntimeException e) {
            new CompiledInput(new AnalysisInput(List.of(), List.of()), folder).close();
            throw e;
        }
        final List<Path> entries = new ArrayList<>(compiled.classDirectories());
        entries.addAll(command.analysedEntries());
        final InputBasis basis = new InputBasis(BasisKind.SOURCES, command.reason(), compiled.report(), null);
        return new CompiledInput(new AnalysisInput(entries, command.classpath(), null, basis)
            .withApplication(command.name(), command.version()).withCode(ProjectInputService.code(command.analysed())),
            folder);
    }
}
