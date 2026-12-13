package de.kimmlingen.dddlens.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Builds local Git repositories with named states from folders of a test, with the installed {@code git}.
 *
 * <p>A folder of the source holds one repository; each of its subfolders is the content of one branch of the same name
 * (each branch an orphan commit, so that the states share nothing). A file {@code tags.txt} next to the subfolders
 * names tags, one per line as {@code <tag> <branch>}. The first branch in the order of the names becomes the default
 * branch, unless a subfolder {@code main} exists.
 */
public final class GitFixture {

    private static final String TAGS = "tags.txt";
    private static final long TIMEOUT_SECONDS = 60;

    private GitFixture() {
    }

    /**
     * Builds one repository per folder of the source below the target.
     *
     * @param source folder with one folder per repository
     * @param target folder that receives the repositories, created if missing
     * @return the repositories by name, sorted
     * @throws UncheckedIOException  if a file cannot be read or written
     * @throws IllegalStateException if {@code git} fails
     */
    public static Map<String, Path> repositories(final Path source, final Path target) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        final Map<String, Path> result = new TreeMap<>();
        for (final Path folder : folders(source)) {
            final String name = folder.getFileName().toString();
            result.put(name, repository(folder, target.resolve(name)));
        }
        return result;
    }

    /**
     * Builds one repository from a folder with one subfolder per branch.
     *
     * @param source folder with one subfolder per branch and optionally {@code tags.txt}
     * @param target folder of the repository; replaced if it exists
     * @return the folder of the repository
     * @throws UncheckedIOException  if a file cannot be read or written
     * @throws IllegalStateException if {@code git} fails or the source has no branch
     */
    public static Path repository(final Path source, final Path target) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        final List<Path> branches = folders(source);
        if (branches.isEmpty()) {
            throw new IllegalStateException("no branch below " + source);
        }
        TestFolders.deleteQuietly(target);
        final Path work = target.resolveSibling(target.getFileName() + ".work");
        TestFolders.deleteQuietly(work);
        try {
            Files.createDirectories(target);
            Files.createDirectories(work);
            final String first = branches.stream().map(path -> path.getFileName().toString())
                .filter("main"::equals).findFirst().orElse(branches.getFirst().getFileName().toString());
            git(target, "init", "--quiet", "--bare", "--initial-branch=" + first);
            git(work, "init", "--quiet", "--initial-branch=" + first);
            for (final Path branch : branches) {
                final String name = branch.getFileName().toString();
                git(work, "checkout", "--quiet", "--orphan", name);
                git(work, "rm", "-rf", "--quiet", "--ignore-unmatch", ".");
                copy(branch, work);
                git(work, "add", "--all");
                git(work, "-c", "user.name=dddlens", "-c", "user.email=dddlens@example.com", "-c",
                    "commit.gpgsign=false", "commit", "--quiet", "--allow-empty", "-m", "state " + name);
                git(work, "push", "--quiet", target.toAbsolutePath().toString(), name + ":refs/heads/" + name);
            }
            final Path tags = source.resolve(TAGS);
            if (Files.isRegularFile(tags)) {
                for (final String line : Files.readAllLines(tags, StandardCharsets.UTF_8)) {
                    final String[] parts = line.trim().split("\\s+");
                    if (parts.length == 2) {
                        git(target, "tag", parts[0], parts[1]);
                    }
                }
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            TestFolders.deleteQuietly(work);
        }
        return target;
    }

    private static List<Path> folders(final Path source) {
        try (Stream<Path> entries = Files.list(source)) {
            return entries.filter(Files::isDirectory).sorted().toList();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                final Path copy = to.resolve(from.relativize(file).toString());
                Files.createDirectories(copy.getParent());
                Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static void git(final Path directory, final String... arguments) {
        final List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(arguments));
        try {
            final Process process = new ProcessBuilder(command).directory(directory.toFile())
                .redirectErrorStream(true).start();
            final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException(String.join(" ", command) + " failed in " + directory + ": "
                    + output);
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted: " + String.join(" ", command), e);
        }
    }
}
