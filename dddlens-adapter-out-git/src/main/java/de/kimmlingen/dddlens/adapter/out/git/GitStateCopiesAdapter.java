package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.StateCopy;
import de.kimmlingen.dddlens.application.workspace.port.out.StateCopiesPort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * Lists and removes the copies of states below {@code states/} of the folder for copies, as the checkout makes them:
 * one folder per project and one per commit in it.
 */
public class GitStateCopiesAdapter implements StateCopiesPort {

    private static final String STATES = "states";

    private final GitCommands git;

    /**
     * Creates the adapter with the git found on the path.
     */
    public GitStateCopiesAdapter() {
        this.git = new GitCommands("git");
    }

    /** {@inheritDoc}. */
    @Override
    public List<StateCopy> list(final Path checkouts) {
        final Path states = checkouts.resolve(STATES);
        if (!Files.isDirectory(states)) {
            return List.of();
        }
        final List<StateCopy> copies = new ArrayList<>();
        try (Stream<Path> projects = Files.list(states)) {
            for (final Path project : projects.filter(Files::isDirectory).sorted().toList()) {
                try (Stream<Path> commits = Files.list(project)) {
                    for (final Path copy : commits.filter(Files::isDirectory).sorted().toList()) {
                        copies.add(new StateCopy(copy, name(project), commit(copy), size(copy), used(copy)));
                    }
                }
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot list the copies in " + states + ": "
                + e.getMessage(), e);
        }
        return copies;
    }

    /** {@inheritDoc}. */
    @Override
    public void delete(final Path copy) {
        try (Stream<Path> files = Files.walk(copy)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                // git keeps its objects read-only, which Windows refuses to delete
                file.toFile().setWritable(true);
                Files.delete(file);
            }
            final Path project = copy.getParent();
            try (Stream<Path> rest = Files.list(project)) {
                if (rest.findAny().isEmpty()) {
                    Files.delete(project);
                }
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot remove the copy " + copy + ": "
                + e.getMessage(), e);
        }
    }

    /** Name of the project folder: the folder name without the short sign of its address. */
    private static String name(final Path project) {
        final String folder = project.getFileName().toString();
        final int dash = folder.lastIndexOf('-');
        return dash > 0 ? folder.substring(0, dash) : folder;
    }

    private String commit(final Path copy) {
        final GitCommands.Result result = git.run(copy, "rev-parse", "--verify", "--quiet", "HEAD");
        return result.successful() ? result.output().strip() : null;
    }

    private static Instant used(final Path copy) throws IOException {
        final Path marker = copy.resolve(".git").resolve(GitCheckoutAdapter.USED);
        if (Files.isRegularFile(marker)) {
            try {
                return Instant.parse(Files.readString(marker, StandardCharsets.UTF_8).strip());
            } catch (final DateTimeParseException e) {
                // an unreadable mark counts as the time of the folder
            }
        }
        return Files.getLastModifiedTime(copy).toInstant();
    }

    private static long size(final Path copy) throws IOException {
        final AtomicLong bytes = new AtomicLong();
        Files.walkFileTree(copy, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(final Path file, final BasicFileAttributes attributes) {
                bytes.addAndGet(attributes.size());
                return FileVisitResult.CONTINUE;
            }
        });
        return bytes.get();
    }
}
