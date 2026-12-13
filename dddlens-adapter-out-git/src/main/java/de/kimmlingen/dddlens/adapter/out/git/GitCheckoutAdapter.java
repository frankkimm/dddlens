package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.port.out.RepositoryCheckoutPort;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.Stream;

/**
 * Fetches a repository of a workspace with the installed git into the folder for copies of dddlens and keeps it at
 * the requested state. Only the requested state is fetched, without submodules; an existing copy at that state is
 * used without network access. A copy with local changes is never changed. Writing git commands run only in that
 * folder; reading the states of a workspace for the architecture diff stays with {@link GitWorkspaceRepositoryAdapter}.
 */
public class GitCheckoutAdapter implements RepositoryCheckoutPort {

    /** File in the git folder of a copy with the time it was used last. */
    public static final String USED = "dddlens-used";

    private final GitCommands git;

    /**
     * Creates the adapter with the git found on the path.
     */
    public GitCheckoutAdapter() {
        this("git");
    }

    /**
     * Creates the adapter with another git program, for tests.
     *
     * @param executable the git program
     */
    GitCheckoutAdapter(final String executable) {
        this.git = new GitCommands(executable);
    }

    /** {@inheritDoc}. */
    @Override
    public CheckedOutRepository checkout(final RepositorySource source, final Path checkouts, final boolean fetch,
            final Duration timeout) {
        final Path copy = checkouts.resolve(source.checkoutPath()).toAbsolutePath().normalize();
        try {
            prepare(source, copy, fetch);
            final String wanted = local(copy, source);
            final String head = head(copy);
            if (wanted != null && wanted.equals(head)) {
                used(copy);
                return new CheckedOutRepository(source, copy, head, false);
            }
            if (wanted == null) {
                if (!fetch) {
                    throw failure("the copy of " + source.url() + " in " + copy + " has no state "
                        + source.requested() + ", and fetching is switched off");
                }
                fetch(copy, source, timeout);
            }
            final String target = local(copy, source);
            if (target == null) {
                throw failure("fetching " + source.url() + " gave no state " + source.requested());
            }
            required(copy, "checking out " + source.requested(), "-c", "advice.detachedHead=false", "checkout",
                "--quiet", "--detach", "--force", target);
            used(copy);
            return new CheckedOutRepository(source, copy, head(copy), wanted == null);
        } catch (final DddlensException e) {
            if (DddlensException.FETCH_FAILED.equals(e.code()) || DddlensException.CHECKOUT_MODIFIED.equals(e.code())) {
                throw e;
            }
            throw new DddlensException(DddlensException.FETCH_FAILED, message(e), e);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.FETCH_FAILED,
                "cannot prepare the copy in " + copy + ": " + e.getMessage(), e);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public FetchedState checkoutRef(final String repository, final String ref, final Path checkouts,
            final boolean fetch, final Duration timeout) {
        return new GitRefCheckout(git).checkout(repository, ref, checkouts, fetch, timeout);
    }

    private void prepare(final RepositorySource source, final Path copy, final boolean fetch) throws IOException {
        if (Files.isDirectory(copy.resolve(".git"))) {
            // a copy of its own per state keeps the outputs of its builds, which need not be ignored by git
            final GitCommands.Result changes = source.perState()
                ? required(copy, "checking the copy", "status", "--porcelain", "--untracked-files=no")
                : required(copy, "checking the copy", "status", "--porcelain");
            if (!changes.output().isBlank()) {
                throw new DddlensException(DddlensException.CHECKOUT_MODIFIED, "the copy of " + source.url()
                    + " in " + copy + " has local changes; dddlens leaves it as it is");
            }
            final String origin = required(copy, "reading the address", "remote", "get-url", "origin").output()
                .strip();
            if (!origin.equals(source.url())) {
                throw failure("the copy in " + copy + " belongs to " + origin + ", not to " + source.url());
            }
            return;
        }
        if (!fetch) {
            throw failure("there is no copy of " + source.url() + " in " + copy + ", and fetching is switched off");
        }
        if (Files.isDirectory(copy) && !empty(copy)) {
            throw failure("the folder " + copy + " for the copy of " + source.url() + " is no git copy");
        }
        Files.createDirectories(copy);
        required(copy, "creating the copy", "init", "--quiet");
        required(copy, "naming the address", "remote", "add", "origin", source.url());
    }

    private void fetch(final Path copy, final RepositorySource source, final Duration timeout) {
        final String[] arguments = source.commit() != null
            ? new String[] {"fetch", "--quiet", "--depth", "1", "--no-tags", "--no-recurse-submodules", "origin",
                source.commit()}
            : new String[] {"fetch", "--quiet", "--depth", "1", "--no-recurse-submodules", "origin",
                "refs/tags/" + source.tag() + ":refs/tags/" + source.tag()};
        final GitCommands.Result result = git.run(copy, timeout, arguments);
        if (!result.successful()) {
            throw failure("cannot fetch " + source.requested() + " from " + source.url() + ": " + result.errors());
        }
    }

    /**
     * The commit of the requested state if the copy knows it, otherwise {@code null}.
     */
    private String local(final Path copy, final RepositorySource source) {
        final String reference = source.commit() != null ? source.commit() + "^{commit}"
            : "refs/tags/" + source.tag() + "^{commit}";
        final GitCommands.Result result = git.run(copy, "rev-parse", "--verify", "--quiet", reference);
        return result.successful() ? result.output().strip() : null;
    }

    private String head(final Path copy) {
        final GitCommands.Result result = git.run(copy, "rev-parse", "--verify", "--quiet", "HEAD");
        return result.successful() ? result.output().strip() : null;
    }

    private GitCommands.Result required(final Path copy, final String step, final String... arguments) {
        final GitCommands.Result result = git.run(copy, arguments);
        if (!result.successful()) {
            throw failure(step + " in " + copy + " failed: " + result.errors());
        }
        return result;
    }

    /**
     * Marks when a copy was used last, for clearing copies that have not been used for a while.
     */
    private static void used(final Path copy) throws IOException {
        Files.writeString(copy.resolve(".git").resolve(USED), Instant.now().toString(), StandardCharsets.UTF_8);
    }

    private static boolean empty(final Path folder) throws IOException {
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.findAny().isEmpty();
        }
    }

    private static DddlensException failure(final String message) {
        return new DddlensException(DddlensException.FETCH_FAILED, message);
    }

    private static String message(final DddlensException e) {
        final String text = e.getMessage();
        return text.startsWith(e.code() + " ") ? text.substring(e.code().length() + 1) : text;
    }
}
