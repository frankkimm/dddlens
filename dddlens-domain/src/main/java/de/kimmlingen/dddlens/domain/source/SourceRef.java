package de.kimmlingen.dddlens.domain.source;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * A place in the sources that a page links to: a line of a file, or a type whose file is only found when the page is
 * written. A place brings its repository, commit and local copy along when it knows them, e.g. a file of a fetched
 * branch; otherwise the page takes those of the documented project.
 *
 * <p>
 * The place travels inside the link of a cell ({@link #link()}), so that the pages need no list of places of their
 * own; the formats resolve it with {@link #target()} after {@link #within(String, String, Path)}.
 *
 * @param kind       a file or a type
 * @param repository address of the repository; {@code null} for that of the project
 * @param commit     the commit; {@code null} for that of the project
 * @param path       a file: its path inside the repository with {@code /}, or an absolute path of a local file; a
 *                   type: its qualified name
 * @param line       line from 1; 0 for the whole file
 * @param copy       folder of the local copy of the repository; {@code null} for that of the project
 */
public record SourceRef(Kind kind, String repository, String commit, String path, int line, Path copy) {

    /** The prefix of the links that carry a place. */
    public static final String PREFIX = "source:";

    private static final String SEPARATOR = "|";

    /**
     * What the place names.
     */
    public enum Kind {
        /** A file. */
        FILE,
        /** A type, found in the sources when the page is written. */
        TYPE
    }

    /**
     * Validates the components.
     *
     * @param kind       kind; required
     * @param repository repository or {@code null}; blank becomes {@code null}
     * @param commit     commit or {@code null}; blank becomes {@code null}
     * @param path       path or name; not blank
     * @param line       line; negative becomes 0
     * @param copy       copy or {@code null}
     */
    public SourceRef {
        if (kind == null) {
            throw new IllegalArgumentException("a place in the sources needs a kind");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("a place in the sources needs a path");
        }
        repository = repository == null || repository.isBlank() ? null : repository.strip();
        commit = commit == null || commit.isBlank() ? null : commit.strip();
        path = kind == Kind.FILE ? path.strip().replace('\\', '/') : path.strip();
        line = Math.max(0, line);
    }

    /**
     * A line of a file of the documented project.
     *
     * @param path path inside the project's repository, or an absolute path of a local file
     * @param line line from 1; 0 for the whole file
     * @return the place
     */
    public static SourceRef file(final String path, final int line) {
        return new SourceRef(Kind.FILE, null, null, path, line, null);
    }

    /**
     * A line of a file of a given repository, e.g. of a fetched branch.
     *
     * @param repository address of the repository
     * @param commit     the commit
     * @param path       path inside the repository
     * @param line       line from 1; 0 for the whole file
     * @param copy       folder of the local copy; {@code null} if there is none
     * @return the place
     */
    public static SourceRef file(final String repository, final String commit, final String path, final int line,
            final Path copy) {
        return new SourceRef(Kind.FILE, repository, commit, path, line, copy);
    }

    /**
     * A line of a type of the documented project.
     *
     * @param qualifiedName qualified name; a nested type is found in the file of its outermost type
     * @param line          line from 1; 0 for the whole file
     * @return the place
     */
    public static SourceRef type(final String qualifiedName, final int line) {
        return new SourceRef(Kind.TYPE, null, null, qualifiedName, line, null);
    }

    /**
     * Returns the link of a cell that carries this place.
     *
     * @return the link, starting with {@link #PREFIX}
     */
    public String link() {
        return PREFIX + String.join(SEPARATOR, kind.name(), Integer.toString(line), encode(repository),
            encode(commit), encode(copy == null ? null : copy.toString()), encode(path));
    }

    /**
     * Reads the place of a link.
     *
     * @param link the link of a cell
     * @return the place; empty if the link carries none
     */
    public static Optional<SourceRef> parse(final String link) {
        if (link == null || !link.startsWith(PREFIX)) {
            return Optional.empty();
        }
        final String[] parts = link.substring(PREFIX.length()).split("\\|", -1);
        if (parts.length != 6) {
            return Optional.empty();
        }
        try {
            final String copy = decode(parts[4]);
            return Optional.of(new SourceRef(Kind.valueOf(parts[0]), decode(parts[2]), decode(parts[3]),
                decode(parts[5]), Integer.parseInt(parts[1]), copy == null ? null : Path.of(copy)));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * Fills what the place leaves open with the repository, commit and copy of the project; a place with a repository
     * of its own keeps its own.
     *
     * @param projectRepository address of the project's repository, or {@code null}
     * @param projectCommit     its commit, or {@code null}
     * @param projectCopy       the project folder, or {@code null}
     * @return the place
     */
    public SourceRef within(final String projectRepository, final String projectCommit, final Path projectCopy) {
        if (repository != null || copy != null) {
            return this;
        }
        return new SourceRef(kind, projectRepository, projectCommit, path, line, projectCopy);
    }

    /**
     * Returns this place of a type as the place of the file found for it.
     *
     * @param file the file of the type, absolute
     * @return the place of the file with the same line, repository, commit and copy
     */
    public SourceRef inFile(final Path file) {
        return new SourceRef(Kind.FILE, repository, commit, file.toAbsolutePath().normalize().toString(), line, copy);
    }

    /**
     * Builds the target of the link: the web view of the hosting service at the commit with the line. A place in a
     * repository without a known host, outside any repository or in a temporary folder has none: outputs are read on
     * other machines and published, so they never name a folder of the machine that wrote them, and such a place
     * stays text. A type has no target until its file is known.
     *
     * @return the target; empty if there is no web view
     */
    public Optional<String> target() {
        if (kind == Kind.TYPE) {
            return Optional.empty();
        }
        final Path local = absolute(path);
        if (local == null) {
            return SourceLinks.hosted(repository, null, commit, path, line);
        }
        final Path root = copy == null ? null : copy.toAbsolutePath().normalize();
        if (root != null && local.startsWith(root)) {
            return SourceLinks.hosted(repository, null, commit, root.relativize(local).toString().replace('\\', '/'),
                line);
        }
        return Optional.empty();
    }

    private static Path absolute(final String path) {
        try {
            final Path candidate = Path.of(path);
            return candidate.isAbsolute() ? candidate.normalize() : null;
        } catch (final InvalidPathException e) {
            return null;
        }
    }

    private static String encode(final String value) {
        return value == null ? "" : URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String decode(final String value) {
        return value.isEmpty() ? null : URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
