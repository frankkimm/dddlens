package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A git repository that dddlens fetches for an application, at a fixed state.
 *
 * @param url      address of the repository ({@code https://}, {@code ssh://}, {@code git@host:path},
 *                 {@code file://})
 * @param commit   full hash of the commit, or {@code null} if a tag names the state
 * @param tag      name of the tag, or {@code null} if a commit names the state
 * @param perState {@code true} for a copy of its own per state, e.g. of a project directory for one of several
 *                 states; {@code false} for one copy per address that moves to the requested state
 */
public record RepositorySource(String url, String commit, String tag, boolean perState) {

    private static final Pattern FULL_HASH = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");

    private static final Pattern SCP_LIKE = Pattern.compile("^[^/@:]+@([^:/]+):(.+)$");

    private static final Pattern WITH_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://([^/]*)(/.*)?$");

    /** First folder of the copy of a repository without host, e.g. a local path or {@code file://}. */
    private static final String LOCAL = "local";

    /**
     * Checks that the address is given and that exactly one of commit and tag names a fixed state.
     *
     * @param url    address; must not be blank
     * @param commit full hash or {@code null}; a blank value counts as missing, upper case is lowered
     * @param tag      tag or {@code null}; a blank value counts as missing
     * @param perState whether every state gets a copy of its own
     */
    public RepositorySource {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("the repository needs a url");
        }
        url = url.strip();
        commit = commit == null || commit.isBlank() ? null : commit.strip().toLowerCase(Locale.ROOT);
        tag = tag == null || tag.isBlank() ? null : tag.strip();
        if ((commit == null) == (tag == null)) {
            throw new IllegalArgumentException("repository " + url + " needs exactly one of commit and tag");
        }
        if (commit != null && !FULL_HASH.matcher(commit).matches()) {
            throw new IllegalArgumentException("commit '" + commit + "' of repository " + url
                + " is not a full hash; a branch is no fixed state");
        }
        final String path = segments(url);
        if (path.isEmpty()) {
            throw new IllegalArgumentException("repository url '" + url + "' names no path");
        }
    }

    /**
     * Requested state as written to reports: the commit or {@code tags/<name>}.
     *
     * @return commit or tag reference
     */
    public String requested() {
        return commit != null ? commit : "tags/" + tag;
    }

    /**
     * Folder of the copy below the folder for fetched repositories: host and path of the address without
     * {@code .git}, for example {@code github.com/acme/shop}. A local address gets {@code local} and its last
     * folder with a short hash of the whole address, for example {@code local/shop-3fa2c1}.
     *
     * @return relative path
     */
    public Path checkoutPath() {
        final String folder = segments(url);
        final String name = folder.substring(folder.lastIndexOf('/') + 1);
        // short, so that the deep folders of a build below it stay within the path length of Windows
        final String shortName = name + "-" + Integer.toHexString(url.hashCode() & 0xffffff);
        if (perState) {
            return Path.of("states", shortName, commit != null ? commit.substring(0, 12) : "tag-" + safe(tag));
        }
        if (folder.startsWith(LOCAL + "/")) {
            // the whole local path below the folder of the copies would double the length of a deep path
            return Path.of(LOCAL, shortName);
        }
        return Path.of(folder);
    }

    /**
     * Creates a repository at a fixed state with one copy per address, as fetched for an application.
     *
     * @param url    address; must not be blank
     * @param commit full hash or {@code null}
     * @param tag    tag or {@code null}
     */
    public RepositorySource(final String url, final String commit, final String tag) {
        this(url, commit, tag, false);
    }

    /**
     * The address of a repository as the workspace file gives it, with a local path relative to the folder of the file:
     * git would read such a path relative to the copy, so it becomes a {@code file:} address. Addresses with a scheme,
     * in the form {@code user@host:path} and absolute paths stay as they are.
     *
     * @param url  the address from the workspace file; {@code null} stays {@code null}
     * @param base the folder of the workspace file
     * @return the address to fetch from
     */
    public static String resolved(final String url, final Path base) {
        if (url == null || url.isBlank()) {
            return url;
        }
        final String address = url.strip();
        if (WITH_SCHEME.matcher(address).matches() || SCP_LIKE.matcher(address).matches()
            || address.startsWith("/") || address.startsWith("\\") || address.matches("^[a-zA-Z]:[\\\\/].*")) {
            return url;
        }
        return base.resolve(address).toAbsolutePath().normalize().toUri().toString();
    }

    /**
     * Creates a state of a local repository, e.g. of a project directory, with a copy of its own.
     *
     * @param repository root of the local repository
     * @param commit     full hash or {@code null}
     * @param tag        tag or {@code null}
     * @return the source
     */
    public static RepositorySource state(final Path repository, final String commit, final String tag) {
        return new RepositorySource(repository.toAbsolutePath().normalize().toUri().toString(), commit, tag, true);
    }

    private static String segments(final String url) {
        String host;
        String path;
        final Matcher scp = SCP_LIKE.matcher(url);
        final Matcher scheme = WITH_SCHEME.matcher(url);
        if (scheme.matches()) {
            host = scheme.group(1);
            path = scheme.group(2) == null ? "" : scheme.group(2);
            if (host.contains("@")) {
                host = host.substring(host.indexOf('@') + 1);
            }
            if (host.contains(":")) {
                host = host.substring(0, host.indexOf(':'));
            }
            if (host.isEmpty()) {
                host = LOCAL;
            }
        } else if (scp.matches()) {
            host = scp.group(1);
            path = scp.group(2);
        } else {
            host = LOCAL;
            path = url;
        }
        final List<String> parts = new ArrayList<>();
        parts.add(safe(host));
        for (final String part : path.replace('\\', '/').split("/")) {
            if (!part.isBlank() && !".".equals(part) && !"..".equals(part)) {
                parts.add(safe(part));
            }
        }
        if (parts.size() < 2) {
            return "";
        }
        final int last = parts.size() - 1;
        if (parts.get(last).endsWith(".git") && parts.get(last).length() > ".git".length()) {
            parts.set(last, parts.get(last).substring(0, parts.get(last).length() - ".git".length()));
        }
        return String.join("/", parts);
    }

    private static String safe(final String part) {
        return part.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
