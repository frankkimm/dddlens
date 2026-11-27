package de.kimmlingen.dddlens.adapter.out.sources;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.CompiledSources;
import de.kimmlingen.dddlens.application.model.LombokUse;
import de.kimmlingen.dddlens.application.model.ProjectModule;
import de.kimmlingen.dddlens.application.model.SkippedFile;
import de.kimmlingen.dddlens.application.model.SourceReport;
import de.kimmlingen.dddlens.application.port.out.ModulePomPort;
import de.kimmlingen.dddlens.application.port.out.SourceCompilationPort;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Compiles the sources of a project with the Eclipse compiler, also when types are missing, and writes one class
 * directory per analysed module in the form {@code <folder>/<module folder>/target/classes}, together with its
 * resources, as a Maven build would.
 */
public class EcjSourceCompilationAdapter implements SourceCompilationPort {

    /** Problems that name a type found neither in the project nor in a dependency. */
    private static final Set<String> MISSING_TYPE = Set.of("UndefinedType", "ImportNotFound", "IsClassPathCorrect");

    /** Extensions of sources in other languages, counted and skipped. */
    private static final Set<String> OTHER_LANGUAGES = Set.of(".kt", ".kts", ".groovy", ".scala");

    private static final Pattern LOMBOK = Pattern.compile("lombok-(\\d[\\w.-]*)\\.jar");

    private final EcjCompiler compiler;

    /**
     * Creates the adapter with a time limit of ten minutes for compiler processes.
     */
    public EcjSourceCompilationAdapter() {
        this(Duration.ofMinutes(10));
    }

    /**
     * Creates the adapter.
     *
     * @param timeout time limit of compiler and delombok processes
     */
    public EcjSourceCompilationAdapter(final Duration timeout) {
        this(new EcjCompiler(timeout));
    }

    /**
     * Creates the adapter with a given compiler, for tests of the fallbacks.
     *
     * @param compiler the compiler
     */
    EcjSourceCompilationAdapter(final EcjCompiler compiler) {
        this.compiler = compiler;
    }

    /** {@inheritDoc}. */
    @Override
    public CompiledSources compile(final List<ProjectModule> analysed, final List<ProjectModule> supporting,
            final List<Path> classpath, final Path targetDirectory) {
        try {
            return compileChecked(analysed, supporting, classpath, targetDirectory);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.COMPILATION_FAILED,
                "cannot compile the sources: " + e.getMessage(), e);
        }
    }

    private CompiledSources compileChecked(final List<ProjectModule> analysed, final List<ProjectModule> supporting,
            final List<Path> classpath, final Path target) throws IOException {
        final Path work = target.resolve(".compiler");
        final Path output = work.resolve("classes");
        Files.createDirectories(output);
        final List<Path> fullClasspath = new ArrayList<>(classpath);
        final Map<Path, ProjectModule> roots = new LinkedHashMap<>();
        final List<SkippedFile> skipped = new ArrayList<>();
        for (final ProjectModule module : analysed) {
            for (final Path root : module.sourceRoots()) {
                roots.put(root.toAbsolutePath().normalize(), module);
                skipped.addAll(otherLanguages(module, root));
            }
        }
        final List<Path> supportingRoots = new ArrayList<>();
        for (final ProjectModule module : supporting) {
            if (module.hasClasses()) {
                fullClasspath.add(module.outputDirectory());
            } else {
                module.sourceRoots().forEach(root -> supportingRoots.add(root.toAbsolutePath().normalize()));
            }
        }
        final String release = release(analysed);
        final String encoding = analysed.isEmpty() ? "UTF-8" : analysed.getFirst().encoding();
        final Optional<Lombok> lombok = lombok(classpath);
        final Compilation compilation = run(lombok, roots, supportingRoots, release, encoding, fullClasspath,
            work, output);
        final EcjLog log = EcjLog.read(compilation.log());

        // dddlens names the module of a class directory after the folder above target/classes, as a Maven build
        // leaves it; two modules in folders of the same name get a number.
        final Map<ProjectModule, Path> directories = new LinkedHashMap<>();
        final Set<String> folders = new HashSet<>();
        for (final ProjectModule module : analysed) {
            final String name = module.directory().getFileName() == null ? module.coordinate().artifactId()
                : module.directory().getFileName().toString();
            String folder = name;
            for (int number = 2; !folders.add(folder); number++) {
                folder = name + "-" + number;
            }
            final Path directory = target.resolve(folder).resolve("target/classes");
            Files.createDirectories(directory);
            // The POM next to it tells the dependencies of the module, as after a Maven build.
            final Path pom = module.directory().resolve("pom.xml");
            if (Files.isRegularFile(pom)) {
                Files.copy(pom, target.resolve(folder).resolve("pom.xml"), StandardCopyOption.REPLACE_EXISTING);
                // The folder of the module in the project, so that the aggregating POMs above it can be read.
                Files.writeString(target.resolve(folder).resolve(ModulePomPort.MODULE_DIRECTORY_FILE),
                    module.directory().toAbsolutePath().normalize().toString());
            }
            directories.put(module, directory);
        }
        final SortedMap<String, SortedSet<String>> missing = new TreeMap<>();
        final List<Path> copied = new ArrayList<>();
        int filesRead = 0;
        for (final EcjLog.Source source : log.sources()) {
            final Optional<Owner> owner = owner(compilation.roots(), source.path());
            if (owner.isEmpty()) {
                continue;
            }
            if (source.syntaxError()) {
                skipped.add(new SkippedFile(relative(owner.get()), SkippedFile.Reason.SYNTAX_ERROR));
                continue;
            }
            filesRead++;
            for (final EcjLog.Problem problem : source.problems()) {
                if (MISSING_TYPE.contains(problem.id()) && !problem.arguments().isEmpty()) {
                    missing.computeIfAbsent(problem.arguments().getFirst(), name -> new TreeSet<>())
                        .add(source.primaryType());
                }
            }
            final Path directory = directories.get(owner.get().module());
            for (final Path classFile : source.classFiles()) {
                final Path copy = directory.resolve(output.relativize(classFile.toAbsolutePath().normalize()));
                Files.createDirectories(copy.getParent());
                Files.copy(classFile, copy, StandardCopyOption.REPLACE_EXISTING);
                copied.add(copy);
            }
        }
        for (final Map.Entry<ProjectModule, Path> entry : directories.entrySet()) {
            copyResources(entry.getKey(), entry.getValue());
        }
        final SourceReport report = new SourceReport(filesRead, skipped, missing, UncompilableMethods.in(copied),
            List.of(), compilation.lombok());
        return new CompiledSources(List.copyOf(directories.values()), report);
    }

    private Compilation run(final Optional<Lombok> lombok, final Map<Path, ProjectModule> roots,
            final List<Path> supportingRoots, final String release, final String encoding, final List<Path> classpath,
            final Path work, final Path output) throws IOException {
        final List<Path> sources = new ArrayList<>(roots.keySet());
        sources.addAll(supportingRoots);
        final Map<Path, Owner> owners = new LinkedHashMap<>();
        roots.forEach((root, module) -> owners.put(root, new Owner(module, root)));
        if (lombok.isPresent()) {
            final EcjCompiler.Job job = new EcjCompiler.Job(release, encoding, classpath, sources, output,
                work.resolve("agent.xml"));
            if (compiler.compileWithAgent(job, lombok.get().archive())) {
                return new Compilation(job.log(), owners,
                    new LombokUse(LombokUse.Mode.AGENT, lombok.get().version()));
            }
            final Optional<Compilation> delomboked = delombok(lombok.get(), roots, supportingRoots, release,
                encoding, classpath, work, output);
            if (delomboked.isPresent()) {
                return delomboked.get();
            }
        }
        final EcjCompiler.Job job = new EcjCompiler.Job(release, encoding, classpath, sources, output,
            work.resolve("compiler.xml"));
        if (!compiler.compile(job)) {
            throw new DddlensException(DddlensException.COMPILATION_FAILED,
                "the Eclipse compiler wrote no log for " + sources);
        }
        final LombokUse use = lombok.map(found -> new LombokUse(LombokUse.Mode.UNAVAILABLE, found.version()))
            .orElse(LombokUse.NONE);
        return new Compilation(job.log(), owners, use);
    }

    private Optional<Compilation> delombok(final Lombok lombok, final Map<Path, ProjectModule> roots,
            final List<Path> supportingRoots, final String release, final String encoding, final List<Path> classpath,
            final Path work, final Path output) throws IOException {
        final Map<Path, Owner> owners = new LinkedHashMap<>();
        final List<Path> sources = new ArrayList<>();
        int index = 0;
        for (final Map.Entry<Path, ProjectModule> root : roots.entrySet()) {
            final Path copy = work.resolve("delombok").resolve(String.valueOf(index++));
            if (!compiler.delombok(lombok.archive(), root.getKey(), copy, classpath, encoding)) {
                return Optional.empty();
            }
            owners.put(copy.toAbsolutePath().normalize(), new Owner(root.getValue(), root.getKey()));
            sources.add(copy);
        }
        sources.addAll(supportingRoots);
        clear(output);
        final EcjCompiler.Job job = new EcjCompiler.Job(release, encoding, classpath, sources, output,
            work.resolve("delombok.xml"));
        if (!compiler.compile(job)) {
            return Optional.empty();
        }
        return Optional.of(new Compilation(job.log(), owners,
            new LombokUse(LombokUse.Mode.DELOMBOK, lombok.version())));
    }

    private static Optional<Owner> owner(final Map<Path, Owner> roots, final Path source) {
        final Path path = source.toAbsolutePath().normalize();
        return roots.entrySet().stream().filter(root -> path.startsWith(root.getKey()))
            .max((a, b) -> Integer.compare(a.getKey().getNameCount(), b.getKey().getNameCount()))
            .map(root -> new Owner(root.getValue().module(),
                root.getValue().root().resolve(root.getKey().relativize(path))));
    }

    private static String relative(final Owner owner) {
        final ProjectModule module = owner.module();
        final Path base = module.directory().toAbsolutePath().normalize();
        final Path original = owner.root();
        final String inModule = original.startsWith(base) ? base.relativize(original).toString()
            : original.getFileName().toString();
        return (module.coordinate().artifactId() + "/" + inModule).replace('\\', '/');
    }

    private static List<SkippedFile> otherLanguages(final ProjectModule module, final Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(root)) {
            final Path base = module.directory().toAbsolutePath().normalize();
            return files.filter(Files::isRegularFile)
                .filter(file -> OTHER_LANGUAGES.stream().anyMatch(file.toString()::endsWith))
                .map(file -> new SkippedFile(module.coordinate().artifactId() + "/"
                    + base.relativize(file.toAbsolutePath().normalize()), SkippedFile.Reason.OTHER_LANGUAGE))
                .toList();
        }
    }

    private static void copyResources(final ProjectModule module, final Path directory) throws IOException {
        for (final Path root : module.resourceRoots()) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (final Path file : files.filter(Files::isRegularFile)
                        .filter(file -> !inGitFolder(root.relativize(file))).toList()) {
                    final Path copy = directory.resolve(root.relativize(file).toString());
                    if (!Files.exists(copy)) {
                        Files.createDirectories(copy.getParent());
                        Files.copy(file, copy);
                    }
                }
            }
        }
    }

    private static boolean inGitFolder(final Path relative) {
        for (final Path part : relative) {
            if (".git".equals(part.toString())) {
                return true;
            }
        }
        return false;
    }

    private static String release(final List<ProjectModule> modules) {
        return modules.stream().map(ProjectModule::release).filter(release -> release != null)
            .map(EcjSourceCompilationAdapter::normalRelease).max(Integer::compare).map(String::valueOf)
            .orElse(EcjCompiler.DEFAULT_RELEASE);
    }

    private static int normalRelease(final String release) {
        final String value = release.startsWith("1.") ? release.substring(2) : release;
        try {
            return Math.max(8, Integer.parseInt(value.strip()));
        } catch (final NumberFormatException e) {
            return Integer.parseInt(EcjCompiler.DEFAULT_RELEASE);
        }
    }

    private static Optional<Lombok> lombok(final List<Path> classpath) {
        for (final Path entry : classpath) {
            final Matcher matcher = LOMBOK.matcher(entry.getFileName() == null ? "" : entry.getFileName().toString());
            if (matcher.matches() && Files.isRegularFile(entry)) {
                return Optional.of(new Lombok(entry, matcher.group(1)));
            }
        }
        return Optional.empty();
    }

    private static void clear(final Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            files.sorted((a, b) -> b.getNameCount() - a.getNameCount()).filter(path -> !path.equals(folder))
                .forEach(path -> {
                    try {
                        Files.delete(path);
                    } catch (final IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
        }
    }

    /**
     * Lombok on the class path of the project.
     *
     * @param archive the archive
     * @param version its version
     */
    private record Lombok(Path archive, String version) {
    }

    /**
     * The module a compiled source folder belongs to, with the original folder for delomboked copies.
     *
     * @param module module
     * @param root   original source folder or file
     */
    private record Owner(ProjectModule module, Path root) {
    }

    /**
     * A finished compilation.
     *
     * @param log    its XML log
     * @param roots  compiled source folders of analysed modules
     * @param lombok how Lombok took part
     */
    private record Compilation(Path log, Map<Path, Owner> roots, LombokUse lombok) {
    }
}
