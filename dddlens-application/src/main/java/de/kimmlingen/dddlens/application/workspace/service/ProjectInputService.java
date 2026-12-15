package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectStructurePort;
import de.kimmlingen.dddlens.application.workspace.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.domain.model.CodeFacts;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Turns the project directory of an application into the input of an analysis: the compiled classes of its modules
 * if every analysed module has them and classes are allowed, otherwise the sources, compiled by dddlens into a
 * temporary folder. Modules of the project never come from a repository.
 *
 * <p>Compiled sources are kept for the next preparation of the same application in this process, e.g. the rules of
 * the web UI after a run: as long as sources, resources, POMs, class path and compiler settings are the same, they
 * are not compiled again. A folder is removed when newer sources replaced it and nobody reads it any more, the last
 * one at the end of the process.
 */
public class ProjectInputService {

    /** Files of a module that describe its build: the POM and the Gradle build scripts. */
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts");

    private final ProjectStructurePort structurePort;
    private final SourceCompilationPort compilationPort;
    private final ArtifactResolutionPort resolutionPort;
    /** The compiled sources per application and project, guarded by itself. */
    private final Map<String, Compiled> compiled = new HashMap<>();
    /** One lock per application and project, so that the same sources are compiled once at a time. */
    private final Map<String, Object> compiling = new ConcurrentHashMap<>();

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
                .withApplication(application.name(), version).withCode(code(analysed)), null);
        }
        if (selection == SourceSelection.CLASSES) {
            throw new DddlensException(DddlensException.CLASSES_MISSING, "module "
                + withoutClasses.coordinate().artifactId() + " has no compiled classes in "
                + withoutClasses.outputDirectory() + "; build the project or choose source auto or sources");
        }
        final Compiled sources = compile(application.name() + '|' + structure.root().toAbsolutePath().normalize(),
            fingerprint(analysed, supporting, classpath), analysed, supporting, classpath);
        supporting.stream().filter(ProjectModule::hasClasses).map(ProjectModule::outputDirectory)
            .forEach(classpath::add);
        final SourceReport report = withUnresolved(sources.sources().report(), structure.unresolved());
        final String reason = selection == SourceSelection.SOURCES ? "sources requested"
            : "module " + withoutClasses.coordinate().artifactId() + " has no compiled classes";
        final InputBasis basis = new InputBasis(BasisKind.SOURCES, reason, report, null);
        return new ProjectInput(new AnalysisInput(sources.sources().classDirectories(), classpath, null, basis)
            .withApplication(application.name(), version).withCode(code(analysed)), once(sources));
    }

    /**
     * The key figures of the code of the analysed modules, from their source folders without what the build
     * generated into {@code target} or {@code build}.
     *
     * @param analysed the analysed modules
     * @return the figures
     */
    public static CodeFacts code(final List<ProjectModule> analysed) {
        final CodeFactsService service = new CodeFactsService();
        return analysed.stream().map(module -> service.collect(module.sourceRoots(), List.of(
            module.directory().resolve("target"), module.directory().resolve("build"))))
            .reduce(CodeFacts.EMPTY, CodeFacts::plus);
    }

    /** Gives the compiled sources back the first time it runs only. */
    private Runnable once(final Compiled sources) {
        final AtomicBoolean released = new AtomicBoolean();
        return () -> {
            if (released.compareAndSet(false, true)) {
                release(sources);
            }
        };
    }

    /**
     * The compiled sources for the fingerprint: those kept from before if it is the same, otherwise compiled anew;
     * the caller holds them until it releases them.
     */
    private Compiled compile(final String key, final String fingerprint, final List<ProjectModule> analysed,
            final List<ProjectModule> supporting, final List<Path> classpath) {
        synchronized (compiling.computeIfAbsent(key, name -> new Object())) {
            synchronized (compiled) {
                final Compiled kept = compiled.get(key);
                if (kept != null && kept.fingerprint().equals(fingerprint)) {
                    kept.users().incrementAndGet();
                    return kept;
                }
            }
            final Path work = temporaryFolder();
            final CompiledSources sources;
            try {
                sources = compilationPort.compile(analysed, supporting, classpath, work);
            } catch (final RuntimeException e) {
                delete(work);
                throw e;
            }
            final Compiled fresh = new Compiled(fingerprint, work, sources, new AtomicInteger(1), new AtomicBoolean());
            synchronized (compiled) {
                if (compiled.isEmpty()) {
                    Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(this::removeAll));
                }
                final Compiled replaced = compiled.put(key, fresh);
                if (replaced != null) {
                    replaced.stale().set(true);
                    if (replaced.users().get() == 0) {
                        delete(replaced.folder());
                    }
                }
            }
            return fresh;
        }
    }

    /** Gives compiled sources back; a folder newer sources replaced goes with its last reader. */
    private void release(final Compiled sources) {
        synchronized (compiled) {
            if (sources.users().decrementAndGet() <= 0 && sources.stale().get()) {
                delete(sources.folder());
            }
        }
    }

    private void removeAll() {
        synchronized (compiled) {
            compiled.values().forEach(sources -> delete(sources.folder()));
            compiled.clear();
        }
    }

    /**
     * What the compilation depends on: per module its coordinate, release and encoding, the files of its source and
     * resource folders and its POM or Gradle build script with size and time of change; then the class path the same
     * way.
     */
    private static String fingerprint(final List<ProjectModule> analysed, final List<ProjectModule> supporting,
            final List<Path> classpath) {
        final MessageDigest digest = sha256();
        final List<ProjectModule> modules = new ArrayList<>(analysed);
        modules.add(null);
        modules.addAll(supporting);
        for (final ProjectModule module : modules) {
            if (module == null) {
                digest.update((byte) '|');
                continue;
            }
            text(digest, module.coordinate().key() + ' ' + module.release() + ' ' + module.encoding() + ' '
                + module.outputDirectory());
            BUILD_FILES.forEach(name -> file(digest, module.directory().resolve(name)));
            module.sourceRoots().forEach(root -> tree(digest, root));
            module.resourceRoots().forEach(root -> tree(digest, root));
        }
        classpath.forEach(entry -> {
            if (Files.isDirectory(entry)) {
                tree(digest, entry);
            } else {
                file(digest, entry);
            }
        });
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void tree(final MessageDigest digest, final Path root) {
        text(digest, "dir " + root);
        if (!Files.isDirectory(root)) {
            return;
        }
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(Files::isRegularFile).sorted().forEach(file -> file(digest, file));
        } catch (final IOException | UncheckedIOException e) {
            // unreadable folder: a fingerprint that matches nothing, so the sources are compiled
            text(digest, "unreadable " + System.nanoTime());
        }
    }

    private static void file(final MessageDigest digest, final Path file) {
        try {
            text(digest, file + " " + Files.size(file) + " " + Files.getLastModifiedTime(file).toMillis());
        } catch (final IOException e) {
            text(digest, file + " missing");
        }
    }

    private static void text(final MessageDigest digest, final String text) {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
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
            report.uncompilableMethods(), unresolved, report.lombok(), report.missingSupertypes());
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
     * @param input   the input
     * @param release gives the compiled sources back after the run; {@code null} for classes
     */
    public record ProjectInput(AnalysisInput input, Runnable release) {
    }

    /**
     * Sources compiled into a folder, with how many read them.
     *
     * @param fingerprint what the compilation depended on
     * @param folder      the folder of the classes
     * @param sources     the class folders and the report of the compilation
     * @param users       preparations that read them and have not released them
     * @param stale       whether newer sources replaced them
     */
    private record Compiled(String fingerprint, Path folder, CompiledSources sources, AtomicInteger users,
            AtomicBoolean stale) {
    }
}
