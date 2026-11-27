package de.kimmlingen.dddlens.adapter.out.sources;

import de.kimmlingen.dddlens.application.port.out.SourceFilePort;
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
 * project folder, skipping build output and hidden folders. The source folders of a project are looked up once.
 */
public class SourceFileAdapter implements SourceFilePort {

    private static final Set<String> SKIPPED = Set.of("target", "build", "node_modules", "out");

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
        return roots.computeIfAbsent(projectDirectory.toAbsolutePath().normalize(), SourceFileAdapter::sourceRoots)
            .stream().map(root -> root.resolve(relative)).filter(Files::isRegularFile).findFirst();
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
                        || SKIPPED.contains(name.toString()))) {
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
}
