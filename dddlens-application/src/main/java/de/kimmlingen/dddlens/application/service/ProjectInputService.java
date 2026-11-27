package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.BasisKind;
import de.kimmlingen.dddlens.application.model.CompiledSources;
import de.kimmlingen.dddlens.application.model.InputBasis;
import de.kimmlingen.dddlens.application.model.ProjectModule;
import de.kimmlingen.dddlens.application.model.ProjectStructure;
import de.kimmlingen.dddlens.application.model.RepositorySettings;
import de.kimmlingen.dddlens.application.model.SourceReport;
import de.kimmlingen.dddlens.application.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.port.out.ProjectStructurePort;
import de.kimmlingen.dddlens.application.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Turns the project directory of an application into the input of an analysis: the compiled classes of its modules
 * if every analysed module has them and classes are allowed, otherwise the sources, compiled by dddlens into a
 * temporary folder. Modules of the project never come from a repository.
 */
public class ProjectInputService {

    private final ProjectStructurePort structurePort;
    private final SourceCompilationPort compilationPort;
    private final ArtifactResolutionPort resolutionPort;

    /**
     * Creates the service.
     *
     * @param structurePort   reader of the modules of a project
     * @param compilationPort compiler of sources
     * @param resolutionPort  resolution of further artifacts named in the workspace file
     */
    public ProjectInputService(final ProjectStructurePort structurePort, final SourceCompilationPort compilationPort,
            final ArtifactResolutionPort resolutionPort) {
        this.structurePort = Objects.requireNonNull(structurePort, "structurePort");
        this.compilationPort = Objects.requireNonNull(compilationPort, "compilationPort");
        this.resolutionPort = Objects.requireNonNull(resolutionPort, "resolutionPort");
    }

    /**
     * Reads the project and chooses classes or sources.
     *
     * @param application      the application
     * @param projectDirectory its project directory
     * @param selection        classes, sources or automatic
     * @param repository       repository settings of the user
     * @return the input and the temporary folder to remove after the run, if sources were compiled
     * @throws DddlensException with {@link DddlensException#INVALID_PROJECT} if the project has no analysable module
     *         or no module of an analysed artifact, with {@link DddlensException#CLASSES_MISSING} if classes are
     *         requested but missing
     */
    public ProjectInput prepare(final Application application, final Path projectDirectory,
            final SourceSelection selection, final RepositorySettings repository) {
        final ProjectStructure structure = structurePort.read(projectDirectory, repository);
        final List<ProjectModule> analysed = analysed(application, structure);
        final List<ProjectModule> supporting = structure.analysableModules().stream()
            .filter(module -> !analysed.contains(module))
            .filter(module -> !structure.excluded(module, application.project()::excludes)).toList();
        final List<Path> classpath = new ArrayList<>(structure.classpath());
        if (!application.classpath().isEmpty()) {
            classpath.addAll(resolutionPort.resolve(List.of(), application.resolvedClasspath(), repository)
                .classpath());
        }
        final ProjectModule withoutClasses = analysed.stream().filter(module -> !module.hasClasses()).findFirst()
            .orElse(null);
        final String version = application.version() != null ? application.version()
            : analysed.getFirst().coordinate().version();
        if (selection != SourceSelection.SOURCES && withoutClasses == null) {
            final List<Path> entries = analysed.stream().map(ProjectModule::outputDirectory).toList();
            supporting.stream().filter(ProjectModule::hasClasses).map(ProjectModule::outputDirectory)
                .forEach(classpath::add);
            final InputBasis basis = new InputBasis(BasisKind.CLASSES_PROJECT,
                "every analysed module has compiled classes", null, null);
            return new ProjectInput(new AnalysisInput(entries, classpath, null, basis)
                .withApplication(application.name(), version), null);
        }
        if (selection == SourceSelection.CLASSES) {
            throw new DddlensException(DddlensException.CLASSES_MISSING, "module "
                + withoutClasses.coordinate().artifactId() + " has no compiled classes in "
                + withoutClasses.outputDirectory() + "; build the project or choose source auto or sources");
        }
        final Path work = temporaryFolder();
        try {
            final CompiledSources compiled = compilationPort.compile(analysed, supporting, classpath, work);
            supporting.stream().filter(ProjectModule::hasClasses).map(ProjectModule::outputDirectory)
                .forEach(classpath::add);
            final SourceReport report = withUnresolved(compiled.report(), structure.unresolved());
            final String reason = selection == SourceSelection.SOURCES ? "sources requested"
                : "module " + withoutClasses.coordinate().artifactId() + " has no compiled classes";
            final InputBasis basis = new InputBasis(BasisKind.SOURCES, reason, report, null);
            return new ProjectInput(new AnalysisInput(compiled.classDirectories(), classpath, null, basis)
                .withApplication(application.name(), version), work);
        } catch (final RuntimeException e) {
            delete(work);
            throw e;
        }
    }

    private static List<ProjectModule> analysed(final Application application, final ProjectStructure structure) {
        final List<ProjectModule> modules;
        if (application.analysis().isEmpty()) {
            modules = structure.analysableModules().stream()
                .filter(module -> !structure.excluded(module, application.project()::excludes)).toList();
        } else {
            modules = new ArrayList<>();
            for (final ArtifactCoordinate coordinate : application.analysis()) {
                modules.add(structure.module(coordinate).orElseThrow(() -> new DddlensException(
                    DddlensException.INVALID_PROJECT, "artifact " + coordinate.key() + " of application "
                        + application.name() + " is no module of the project in " + structure.root())));
            }
        }
        if (modules.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_PROJECT,
                "the project in " + structure.root() + " has no module with sources to analyse");
        }
        return List.copyOf(modules);
    }

    private static SourceReport withUnresolved(final SourceReport report, final List<String> unresolved) {
        return new SourceReport(report.filesRead(), report.skippedFiles(), report.missingTypes(),
            report.uncompilableMethods(), unresolved, report.lombok());
    }

    private static Path temporaryFolder() {
        try {
            return Files.createTempDirectory("dddlens-sources-");
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.COMPILATION_FAILED,
                "cannot create a temporary folder: " + e.getMessage(), e);
        }
    }

    /**
     * Removes a temporary folder with its content as far as possible; read-only files are made writable first.
     * Missing folders are ignored, and a file that cannot be removed stays in the temporary folder of the system
     * instead of failing the run.
     *
     * @param folder folder or {@code null}
     */
    static void delete(final Path folder) {
        if (folder == null || !Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> {
                try {
                    file.toFile().setWritable(true);
                    Files.delete(file);
                } catch (final IOException e) {
                    // left for the cleaning of the temporary folder of the system
                }
            });
        } catch (final IOException | UncheckedIOException e) {
            // left for the cleaning of the temporary folder of the system
        }
    }

    /**
     * Input of an application from its project.
     *
     * @param input            the input
     * @param temporaryFolder  folder of the compiled sources, removed after the run; {@code null} for classes
     */
    public record ProjectInput(AnalysisInput input, Path temporaryFolder) {
    }
}
