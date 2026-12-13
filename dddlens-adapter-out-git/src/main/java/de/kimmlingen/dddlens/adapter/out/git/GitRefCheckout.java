package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.error.DddlensException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Fetches a repository at a branch, tag or commit into a copy of its own per state, as deliveries name them: the copy
 * lies in {@code <checkouts>/<host>/<path>@<ref>}, only the state is fetched, without submodules. A branch is resolved
 * to its commit with {@code git ls-remote}. Every failure is a result, not an exception.
 */
final class GitRefCheckout {

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}");

    /** The state a repository has checked out: {@code ref: HEAD}. */
    private static final String HEAD = "HEAD";

    private final GitCommands git;

    /**
     * Creates the checkout.
     *
     * @param git the git commands
     */
    GitRefCheckout(final GitCommands git) {
        this.git = git;
    }

    /**
     * Makes sure that a copy is at the state.
     *
     * @param repository address or local path
     * @param ref        branch, tag or full commit
     * @param checkouts  folder for copies
     * @param fetch      whether to fetch
     * @param timeout    time limit of fetching
     * @return the copy, or why there is none
     */
    FetchedState checkout(final String repository, final String ref, final Path checkouts, final boolean fetch,
            final Duration timeout) {
        final Path copy = checkouts.resolve(folder(repository, ref)).toAbsolutePath().normalize();
        try {
            final boolean exists = Files.isDirectory(copy.resolve(".git"));
            if (exists) {
                final String problem = problem(copy, repository);
                if (problem != null) {
                    return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, problem);
                }
            }
            if (!fetch) {
                final String head = exists ? head(copy) : null;
                return head == null ? FetchedState.missing(repository, ref, FetchedState.Status.FAILED,
                    "there is no copy of " + repository + " at " + ref + " in the copies (" + folder(repository, ref)
                        .toString().replace('\\', '/') + ")"
                        + ", and fetching is switched off")
                    : reused(repository, ref, copy, head);
            }
            final Remote remote = remote(repository, ref, checkouts, timeout);
            if (remote.failure() != null) {
                return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, remote.failure());
            }
            if (remote.commit() == null) {
                return FetchedState.missing(repository, ref, FetchedState.Status.UNKNOWN_REF, repository
                    + " has no branch, tag or commit " + ref);
            }
            if (exists && remote.commit().equals(head(copy))) {
                return reused(repository, ref, copy, remote.commit());
            }
            if (!exists) {
                if (Files.isDirectory(copy) && !empty(copy)) {
                    return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, "the folder " + copy
                        + " for the copy of " + repository + " is no git copy");
                }
                Files.createDirectories(copy);
                required(copy, "creating the copy", "init", "--quiet");
                required(copy, "naming the address", "remote", "add", "origin", repository);
            }
            if (!known(copy, remote.commit())) {
                final GitCommands.Result fetched = git.run(copy, timeout, "fetch", "--quiet", "--depth", "1",
                    "--no-tags", "--no-recurse-submodules", "origin", remote.reference());
                if (!fetched.successful()) {
                    return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, "cannot fetch " + ref
                        + " from " + repository + ": " + fetched.errors());
                }
            }
            required(copy, "checking out " + ref, "-c", "advice.detachedHead=false", "checkout", "--quiet",
                "--detach", "--force", remote.commit());
            used(copy);
            return new FetchedState(repository, ref, copy, head(copy), FetchedState.Status.FETCHED, null);
        } catch (final DddlensException e) {
            return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, e.getMessage());
        } catch (final IOException e) {
            return FetchedState.missing(repository, ref, FetchedState.Status.FAILED, "cannot prepare the copy in "
                + copy + ": " + e.getMessage());
        }
    }

    /**
     * Folder of the copy of a state below the folder for copies: host and path of the address, or {@code local} and
     * the name of a local repository, followed by {@code @} and the state.
     *
     * @param repository address or local path
     * @param ref        branch, tag or commit
     * @return the relative folder
     */
    static Path folder(final String repository, final String ref) {
        String rest = repository.strip().replace('\\', '/');
        final String state = "@" + safe(COMMIT.matcher(ref).matches() ? ref.substring(0, 12) : ref);
        final int scheme = rest.indexOf("://");
        if (scheme > 0 && !rest.startsWith("file://")) {
            rest = rest.substring(scheme + 3);
            rest = rest.substring(rest.indexOf('@') + 1);
        } else if (rest.matches("^[^/@]+@[^:/]+:.*")) {
            rest = rest.substring(rest.indexOf('@') + 1).replaceFirst(":", "/");
        } else {
            final String path = rest.startsWith("file://") ? rest.substring("file://".length()) : rest;
            final String trimmed = path.replaceAll("/+$", "");
            final String name = trimmed.substring(trimmed.lastIndexOf('/') + 1).replaceAll("\\.git$", "");
            return Path.of("local", safe(name) + "-" + Integer.toHexString(repository.hashCode() & 0xffffff) + state);
        }
        rest = rest.replaceAll("\\.git/?$", "").replaceAll("/+$", "");
        final String[] parts = rest.split("/");
        final StringBuilder path = new StringBuilder();
        for (int index = 0; index < parts.length; index++) {
            final String part = index == 0 ? parts[index].replaceAll(":\\d+$", "") : parts[index];
            if (!part.isBlank()) {
                path.append(path.isEmpty() ? "" : "/").append(safe(part.toLowerCase(Locale.ROOT)));
            }
        }
        return Path.of(path + state);
    }

    private Remote remote(final String repository, final String ref, final Path checkouts, final Duration timeout)
            throws IOException {
        if (COMMIT.matcher(ref).matches()) {
            return new Remote(ref, ref, null);
        }
        Files.createDirectories(checkouts);
        if (HEAD.equals(ref)) {
            // the checked-out state of a repository, e.g. the one of the workspace itself
            final GitCommands.Result head = git.run(checkouts, timeout, "ls-remote", repository, HEAD);
            if (!head.successful()) {
                return new Remote(null, null, "cannot reach " + repository + ": " + head.errors());
            }
            return head.output().lines().map(line -> line.strip().split("\\s+"))
                .filter(fields -> fields.length == 2 && HEAD.equals(fields[1])).findFirst()
                .map(fields -> new Remote(fields[0], HEAD, null)).orElse(new Remote(null, null, null));
        }
        final GitCommands.Result listed = git.run(checkouts, timeout, "ls-remote", repository, "refs/heads/" + ref,
            "refs/tags/" + ref, "refs/tags/" + ref + "^{}");
        if (!listed.successful()) {
            return new Remote(null, null, "cannot reach " + repository + ": " + listed.errors());
        }
        String branch = null;
        String tag = null;
        String peeled = null;
        for (final String line : listed.output().split("\\R")) {
            final String[] fields = line.strip().split("\\s+");
            if (fields.length != 2) {
                continue;
            }
            if (fields[1].equals("refs/heads/" + ref)) {
                branch = fields[0];
            } else if (fields[1].equals("refs/tags/" + ref + "^{}")) {
                peeled = fields[0];
            } else if (fields[1].equals("refs/tags/" + ref)) {
                tag = fields[0];
            }
        }
        if (branch != null) {
            return new Remote(branch, "refs/heads/" + ref, null);
        }
        if (tag != null) {
            return new Remote(peeled != null ? peeled : tag, "refs/tags/" + ref, null);
        }
        return new Remote(null, null, null);
    }

    private String problem(final Path copy, final String repository) {
        final GitCommands.Result changes = git.run(copy, "status", "--porcelain", "--untracked-files=no");
        if (!changes.successful() || !changes.output().isBlank()) {
            return "the copy of " + repository + " in " + copy + " has local changes; dddlens leaves it as it is";
        }
        final GitCommands.Result origin = git.run(copy, "remote", "get-url", "origin");
        if (!origin.successful() || !origin.output().strip().equals(repository)) {
            return "the copy in " + copy + " belongs to " + origin.output().strip() + ", not to " + repository;
        }
        return null;
    }

    private boolean known(final Path copy, final String commit) {
        return git.run(copy, "cat-file", "-e", commit + "^{commit}").successful();
    }

    private String head(final Path copy) {
        final GitCommands.Result result = git.run(copy, "rev-parse", "--verify", "--quiet", "HEAD");
        return result.successful() ? result.output().strip() : null;
    }

    private FetchedState reused(final String repository, final String ref, final Path copy, final String commit)
            throws IOException {
        used(copy);
        return new FetchedState(repository, ref, copy, commit, FetchedState.Status.REUSED, null);
    }

    private void required(final Path copy, final String step, final String... arguments) {
        final GitCommands.Result result = git.run(copy, arguments);
        if (!result.successful()) {
            throw new DddlensException(DddlensException.FETCH_FAILED, step + " in " + copy + " failed: "
                + result.errors());
        }
    }

    private static void used(final Path copy) throws IOException {
        Files.writeString(copy.resolve(".git").resolve(GitCheckoutAdapter.USED), Instant.now().toString(),
            StandardCharsets.UTF_8);
    }

    private static boolean empty(final Path folder) throws IOException {
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.findAny().isEmpty();
        }
    }

    private static String safe(final String text) {
        return text.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /**
     * What the repository says about a reference.
     *
     * @param commit    the commit; {@code null} if unknown
     * @param reference the reference to fetch
     * @param failure   why the repository could not be asked; {@code null} if it answered
     */
    private record Remote(String commit, String reference, String failure) {
    }
}
