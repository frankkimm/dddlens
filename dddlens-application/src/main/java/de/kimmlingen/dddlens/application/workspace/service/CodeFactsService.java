package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Collects the key figures of the code while a project is read: the source files in the source folders of the
 * analysed modules, their lines with content and the largest of them. Folders inside the build folder of a module hold
 * generated code and do not count; neither do files of other kinds, e.g. resources a build puts next to the sources.
 */
public class CodeFactsService {

    /** Extensions of source files on the JVM. */
    private static final Set<String> SOURCES = Set.of("java", "kt", "kts", "groovy", "scala");

    private static final int BUFFER = 8192;

    /**
     * Collects the figures of the source folders of one module.
     *
     * @param roots        its source folders; missing ones are skipped
     * @param buildFolders its build folders, e.g. {@code target}; source folders inside them are skipped
     * @return the figures; {@link CodeFacts#EMPTY} without source files
     */
    public CodeFacts collect(final Collection<Path> roots, final Collection<Path> buildFolders) {
        final Set<Path> counted = new LinkedHashSet<>();
        for (final Path root : roots) {
            final Path normalized = root.toAbsolutePath().normalize();
            if (buildFolders.stream().noneMatch(build -> normalized.startsWith(build.toAbsolutePath().normalize()))) {
                counted.add(normalized);
            }
        }
        CodeFacts facts = CodeFacts.EMPTY;
        for (final Path root : counted) {
            facts = facts.plus(folder(root));
        }
        return facts;
    }

    private static CodeFacts folder(final Path root) {
        if (!Files.isDirectory(root)) {
            return CodeFacts.EMPTY;
        }
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).filter(CodeFactsService::isSource)
                .map(file -> CodeFacts.of(new CodeFacts.SourceFile(type(root, file), lines(file))))
                .reduce(CodeFacts.EMPTY, CodeFacts::plus);
        } catch (final IOException | UncheckedIOException e) {
            // an unreadable folder counts as empty; the figures describe the code, they are no condition of the run
            return CodeFacts.EMPTY;
        }
    }

    private static boolean isSource(final Path file) {
        final String name = file.getFileName().toString();
        final int dot = name.lastIndexOf('.');
        return dot > 0 && SOURCES.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** The qualified name of the type a file declares, from its path below the source folder. */
    private static String type(final Path root, final Path file) {
        final String relative = root.relativize(file).toString().replace('\\', '/');
        return relative.substring(0, relative.lastIndexOf('.')).replace('/', '.');
    }

    /** Lines with at least one character other than white space, read as bytes so that the encoding does not matter. */
    private static long lines(final Path file) {
        long lines = 0;
        boolean content = false;
        final byte[] buffer = new byte[BUFFER];
        try (InputStream in = Files.newInputStream(file)) {
            for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
                for (int index = 0; index < read; index++) {
                    final byte value = buffer[index];
                    if (value == '\n') {
                        lines += content ? 1 : 0;
                        content = false;
                    } else if (value != ' ' && value != '\t' && value != '\r' && value != '\f') {
                        content = true;
                    }
                }
            }
        } catch (final IOException e) {
            return 0;
        }
        return lines + (content ? 1 : 0);
    }
}
