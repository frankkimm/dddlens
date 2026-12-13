package de.kimmlingen.dddlens.adapter.out.bpmn;

import de.kimmlingen.dddlens.application.process.port.out.ProcessModelPort;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessModelSource;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.spi.ProcessModelExtension;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Finds the BPMN 2.0 files of an application and reads them with the dialects of the engines: among the entries of
 * the analysis (the same file in several entries counts once) and in the further sources of the workspace.
 */
public class BpmnProcessModelAdapter implements ProcessModelPort {

    /** How deep below the project the modules are searched. */
    private static final int MODULE_DEPTH = 4;

    /** Folders that hold no module: sources, build outputs, dependencies of the frontend. */
    private static final Set<String> SKIPPED = Set.of("src", "target", "build", "node_modules", "out", "bin");

    private final BpmnModelReader reader;

    /**
     * Creates the adapter.
     *
     * @param dialects the dialects of the engines
     */
    public BpmnProcessModelAdapter(final List<ProcessModelExtension> dialects) {
        this.reader = new BpmnModelReader(dialects);
    }

    /** {@inheritDoc}. */
    @Override
    public ModelsRead read(final String application, final List<Path> entries,
            final List<ProcessModelSource> further) {
        return read(application, entries, further, null);
    }

    /** {@inheritDoc}. */
    @Override
    public ModelsRead read(final String application, final List<Path> entries,
            final List<ProcessModelSource> further, final Path project) {
        final List<ProcessModel> models = new ArrayList<>();
        final List<Unreadable> unreadable = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final ProcessModel.Origin own = new ProcessModel.Origin(application, null);
        for (final Path entry : entries) {
            for (final ProcessFileFinder.Found found : ProcessFileFinder.find(entry)) {
                if (seen.add(found.path())) {
                    read(own, found.path(), found, models, unreadable, project);
                }
            }
        }
        for (final ProcessModelSource source : further) {
            if (source.location() == null) {
                unreadable.add(new Unreadable(source.label(), source.problem()));
                continue;
            }
            if (!Files.exists(source.location())) {
                unreadable.add(new Unreadable(source.label(), "not found: " + source.location()));
                continue;
            }
            final ProcessModel.Origin origin = new ProcessModel.Origin(application, source.label());
            final Set<String> seenHere = new LinkedHashSet<>();
            for (final ProcessFileFinder.Found found : ProcessFileFinder.find(source.location())) {
                if (seenHere.add(found.path())) {
                    read(origin, found.path(), found, models, unreadable, null);
                }
            }
        }
        return new ModelsRead(models, unreadable);
    }

    /**
     * The source of a file found among compiled classes: the same path among the resources of the module, if there.
     *
     * @param file the file found, or {@code null}
     * @param path its path inside the place it was found
     * @return the source file, or the file found
     */
    static Path source(final Path file, final String path) {
        return source(file, path, null);
    }

    /**
     * The source of a file found among compiled classes: the same path among the resources of the module next to the
     * classes, else, for classes compiled outside the project (e.g. from its sources in a temporary folder), among
     * the resources of a module of the project; with several, the module named like the folder of the classes.
     *
     * @param file    the file found, or {@code null}
     * @param path    its path inside the place it was found
     * @param project folder of the project; {@code null} if unknown
     * @return the source file, or the file found
     */
    static Path source(final Path file, final String path, final Path project) {
        if (file == null) {
            return null;
        }
        Path root = file;
        for (int depth = path.split("/").length; depth > 0 && root != null; depth--) {
            root = root.getParent();
        }
        if (root != null && root.getFileName() != null && root.getParent() != null
            && root.getFileName().toString().equals("classes")
            && root.getParent().getFileName().toString().equals("target")) {
            final Path resource = root.getParent().resolveSibling("src").resolve("main/resources").resolve(path);
            if (Files.isRegularFile(resource)) {
                return resource.normalize();
            }
            if (project != null && !file.toAbsolutePath().normalize().startsWith(project.toAbsolutePath()
                .normalize())) {
                final Path module = root.getParent().getParent();
                return inProject(project, path, module == null || module.getFileName() == null ? null
                    : module.getFileName().toString()).orElse(file);
            }
        }
        return file;
    }

    /** The resource {@code src/main/resources/<path>} of a module of the project, unique or of the named module. */
    private static Optional<Path> inProject(final Path project, final String path, final String moduleName) {
        final List<Path> found = new ArrayList<>();
        final Deque<Path> open = new ArrayDeque<>(List.of(project.toAbsolutePath().normalize()));
        while (!open.isEmpty()) {
            final Path module = open.pop();
            final Path resource = module.resolve("src/main/resources").resolve(path);
            if (Files.isRegularFile(resource)) {
                found.add(resource.normalize());
            }
            if (module.getNameCount() - project.toAbsolutePath().normalize().getNameCount() >= MODULE_DEPTH) {
                continue;
            }
            try (Stream<Path> children = Files.list(module)) {
                children.filter(Files::isDirectory).filter(child -> !SKIPPED.contains(child.getFileName().toString())
                    && !child.getFileName().toString().startsWith(".")).sorted().forEach(open::add);
            } catch (final IOException | UncheckedIOException e) {
                // an unreadable folder holds no module
            }
        }
        if (found.size() == 1) {
            return Optional.of(found.getFirst());
        }
        final List<Path> named = found.stream().filter(resource -> moduleName != null
            && moduleName.equals(name(moduleOf(resource, path)))).toList();
        return named.size() == 1 ? Optional.of(named.getFirst()) : Optional.empty();
    }

    /** The folder of the module of a resource: above {@code src/main/resources} and the path. */
    private static Path moduleOf(final Path resource, final String path) {
        Path module = resource;
        for (int up = path.split("/").length + 3; up > 0 && module != null; up--) {
            module = module.getParent();
        }
        return module;
    }

    private static String name(final Path folder) {
        return folder == null || folder.getFileName() == null ? null : folder.getFileName().toString();
    }

    private void read(final ProcessModel.Origin origin, final String path, final ProcessFileFinder.Found found,
            final List<ProcessModel> models, final List<Unreadable> unreadable, final Path project) {
        final String shown = origin.further() ? origin.source() + ": " + path : path;
        if (found.content() == null) {
            unreadable.add(new Unreadable(shown, found.problem()));
            return;
        }
        try {
            models.add(reader.read(origin, path, found.content()).withFile(source(found.file(), path, project)));
        } catch (final BpmnModelReader.UnreadableModelException e) {
            unreadable.add(new Unreadable(shown, e.getMessage()));
        }
    }
}
