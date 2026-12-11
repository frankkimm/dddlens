package de.kimmlingen.dddlens.adapter.out.java.sources;

import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds the source file of a type below the Java source folders of a project: every {@code src/main/java} below the
 * project folder, skipping build output and hidden folders. The source folders of a project are looked up once they
 * are found; a folder without any is looked at again, since a copy of a fixed state may appear later.
 */
public class SourceFileAdapter implements SourceFilePort {

    private static final Set<String> SKIPPED = Set.of("target", "build", "node_modules");

    /** Build output of an IDE beside a build file; elsewhere {@code out} is a package, e.g. {@code adapter/out}. */
    private static final String IDE_OUTPUT = "out";

    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts",
        "package.json");

    private static final int MAX_DEPTH = 8;

    private final Map<Path, List<Path>> roots = new ConcurrentHashMap<>();

    /**
     * Creates the adapter.
     */
    public SourceFileAdapter() {
        // source folders are looked up on first use
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Path> locate(final Path projectDirectory, final String type) {
        final String outer = outermost(type);
        final String relative = outer.replace('.', '/') + ".java";
        final Path project = projectDirectory.toAbsolutePath().normalize();
        List<Path> found = roots.get(project);
        if (found == null) {
            found = sourceRoots(project);
            // a folder without sources is not remembered: a copy of a fixed state may appear later
            if (!found.isEmpty()) {
                roots.put(project, found);
            }
        }
        return found.stream().map(root -> root.resolve(relative)).filter(Files::isRegularFile).findFirst();
    }

    private static String outermost(final String type) {
        final String plain = type.contains("$") ? type.substring(0, type.indexOf('$')) : type;
        final String[] parts = plain.split("\\.");
        final StringBuilder name = new StringBuilder();
        for (final String part : parts) {
            if (!name.isEmpty()) {
                name.append('.');
            }
            name.append(part);
            if (!part.isEmpty() && Character.isUpperCase(part.charAt(0))) {
                break;
            }
        }
        return name.toString();
    }

    private static List<Path> sourceRoots(final Path project) {
        final List<Path> found = new ArrayList<>();
        if (!Files.isDirectory(project)) {
            return found;
        }
        try {
            Files.walkFileTree(project, Set.of(), MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(final Path directory, final BasicFileAttributes attributes) {
                    final Path name = directory.getFileName();
                    if (!directory.equals(project) && name != null && (name.toString().startsWith(".")
                        || SKIPPED.contains(name.toString()) || ideOutput(directory))) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (directory.endsWith(Path.of("src", "main", "java"))) {
                        found.add(directory);
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        return List.copyOf(found);
    }

    /** Whether the folder is the build output of an IDE: named {@code out} and lying beside a build file. */
    private static boolean ideOutput(final Path directory) {
        final Path parent = directory.getParent();
        return IDE_OUTPUT.equals(String.valueOf(directory.getFileName())) && parent != null
            && BUILD_FILES.stream().anyMatch(file -> Files.isRegularFile(parent.resolve(file)));
    }
}
