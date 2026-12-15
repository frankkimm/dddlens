package de.kimmlingen.dddlens.domain.source;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds links to a place in a file of a Git repository: the web view of the hosting service at a commit, with the
 * line, or the file of the local copy where the service is not known. One place for the patterns of the services,
 * used by every output that points into sources.
 */
public final class SourceLinks {

    private static final Pattern SCP = Pattern.compile("^(?:[^@/]+@)?([^:/]+):(?!//)(.+)$");

    /** Web view of a file on GitHub: {@code <repository>/blob/<ref>/<path>}. */
    private static final Pattern GITHUB_FILE = Pattern.compile("^(https?://[^/]+/[^/]+/[^/]+)/blob/([^/]+)/(.+)$");

    /** Web view of a file on GitLab, in groups of any depth: {@code <repository>/-/blob/<ref>/<path>}. */
    private static final Pattern GITLAB_FILE = Pattern.compile("^(https?://[^/]+/.+?)/-/blob/([^/]+)/(.+)$");

    /** Web view of a file on Bitbucket Data Center: {@code /projects/<p>/repos/<r>/browse/<path>}. */
    private static final Pattern SERVER_FILE = Pattern.compile(
        "^(https?://[^/]+(?:/[^/]+)*?)/projects/([^/]+)/repos/([^/]+)/browse/(.+)$");

    /**
     * A file of a repository as a web view addresses it.
     *
     * @param repository address of the repository to fetch, e.g. {@code https://github.com/org/repo}
     * @param ref        branch, tag or commit; {@code null} if the address names none, i.e. the default branch
     * @param path       path of the file inside the repository, without leading slash
     */
    public record WebLocation(String repository, String ref, String path) {

        /**
         * Checks the parts.
         *
         * @param repository address of the repository, not blank
         * @param ref        branch, tag or commit; {@code null} or blank for the default branch, kept as {@code null}
         * @param path       path of the file, not blank
         */
        public WebLocation {
            if (repository == null || repository.isBlank() || path == null || path.isBlank()) {
                throw new IllegalArgumentException("A web location needs a repository and a path");
            }
            ref = ref == null || ref.isBlank() ? null : ref;
        }
    }

    private SourceLinks() {
    }

    /** Kind of hosting service, which decides the form of the link. */
    public enum Host {

        /** Paths {@code /blob/<commit>/<path>#L<line>}. */
        GITHUB,

        /** Paths {@code /-/blob/<commit>/<path>#L<line>}. */
        GITLAB,

        /** Paths {@code /src/<commit>/<path>#lines-<line>}. */
        BITBUCKET,

        /** Bitbucket Data Center: {@code /projects/<p>/repos/<r>/browse/<path>?at=<commit>#<line>}. */
        BITBUCKET_SERVER,

        /** Gitea, Forgejo, Codeberg: {@code /src/commit/<commit>/<path>#L<line>}. */
        GITEA,

        /** Azure DevOps: {@code ?path=/<path>&version=GC<commit>&line=<line>}. */
        AZURE_DEVOPS;

        /**
         * Recognises the service from the name of the host and the path of a web address.
         *
         * @param web the web address of the repository
         * @return the service, if recognised
         */
        public static Optional<Host> of(final String web) {
            final URI uri = URI.create(web);
            final String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            final String path = uri.getPath() == null ? "" : uri.getPath();
            if (host.contains("github")) {
                return Optional.of(GITHUB);
            }
            if (host.contains("gitlab")) {
                return Optional.of(GITLAB);
            }
            if (host.equals("bitbucket.org")) {
                return Optional.of(BITBUCKET);
            }
            if (path.startsWith("/scm/") || path.contains("/projects/") && path.contains("/repos/")) {
                return Optional.of(BITBUCKET_SERVER);
            }
            if (host.contains("gitea") || host.contains("forgejo") || host.equals("codeberg.org")) {
                return Optional.of(GITEA);
            }
            if (host.equals("dev.azure.com") || host.endsWith(".visualstudio.com") || path.contains("/_git/")) {
                return Optional.of(AZURE_DEVOPS);
            }
            return Optional.empty();
        }
    }

    /**
     * Turns the address of a repository into its web address: SSH forms become {@code https}, a trailing
     * {@code .git} and slash are removed.
     *
     * @param repository the address as written, e.g. {@code git@github.com:org/repo.git}
     * @return the web address; empty for a local path or an address that is none
     */
    public static Optional<String> web(final String repository) {
        if (repository == null || repository.isBlank()) {
            return Optional.empty();
        }
        String address = repository.strip();
        final Matcher scp = SCP.matcher(address);
        if (!address.contains("://") && scp.matches() && scp.group(1).contains(".")) {
            address = "https://" + scp.group(1) + "/" + scp.group(2);
        }
        if (address.startsWith("ssh://")) {
            address = "https://" + address.substring("ssh://".length()).replaceFirst("^[^@/]+@", "")
                .replaceFirst(":\\d+/", "/");
        }
        address = address.replaceFirst("^http://", "https://").replaceFirst("^(https://)[^@/]+@", "$1");
        if (!address.startsWith("https://")) {
            return Optional.empty();
        }
        address = address.replaceAll("/+$", "").replaceAll("\\.git$", "");
        return Optional.of(address);
    }

    /**
     * Builds the link into the web view of the hosting service.
     *
     * @param repository address of the repository
     * @param host       kind of service; {@code null} to recognise it from the address
     * @param commit     the commit
     * @param path       path of the file inside the repository
     * @param line       line from 1; 0 or less for the whole file
     * @return the link; empty if the service or the commit is not known
     */
    public static Optional<String> hosted(final String repository, final Host host, final String commit,
            final String path, final int line) {
        if (commit == null || commit.isBlank() || path == null) {
            return Optional.empty();
        }
        final Optional<String> web = web(repository);
        if (web.isEmpty()) {
            return Optional.empty();
        }
        final Optional<Host> kind = host != null ? Optional.of(host) : Host.of(web.get());
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        final String base = web.get();
        final String file = path.replace('\\', '/').replaceFirst("^/+", "");
        final boolean lined = line > 0;
        return Optional.of(switch (kind.get()) {
            case GITHUB -> base + "/blob/" + commit + "/" + file + (lined ? "#L" + line : "");
            case GITLAB -> base + "/-/blob/" + commit + "/" + file + (lined ? "#L" + line : "");
            case BITBUCKET -> base + "/src/" + commit + "/" + file + (lined ? "#lines-" + line : "");
            case BITBUCKET_SERVER -> server(base) + "/browse/" + file + "?at=" + commit + (lined ? "#" + line : "");
            case GITEA -> base + "/src/commit/" + commit + "/" + file + (lined ? "#L" + line : "");
            case AZURE_DEVOPS -> base + "?path=/" + file + "&version=GC" + commit + (lined ? "&line=" + line
                + "&lineEnd=" + line + "&lineStartColumn=1&lineEndColumn=1" : "");
        });
    }

    /**
     * Splits the address of a file in the web view of a hosting service into repository, ref and path, the reverse
     * of {@link #hosted}: GitHub {@code …/blob/<ref>/<path>}, GitLab {@code …/-/blob/<ref>/<path>} and Bitbucket
     * Data Center {@code …/projects/<P>/repos/<r>/browse/<path>[?at=<ref>]}, whose repository is fetched at
     * {@code …/scm/<p>/<r>.git}. A query and an anchor of the other forms are dropped; the scheme stays, so that the
     * mapping of repositories matches the address as written, and the path is decoded. In the forms of GitHub and
     * GitLab the ref is the first segment after {@code blob}: a branch with a slash in its name cannot be told from
     * the path there.
     *
     * @param url the address, e.g. {@code https://github.com/org/repo/blob/main/catalog/apis.yaml}
     * @return the parts; empty if the address has none of these forms
     */
    public static Optional<WebLocation> parse(final String url) {
        if (url == null) {
            return Optional.empty();
        }
        final String address = url.strip();
        final int anchor = address.indexOf('#');
        final String withQuery = anchor < 0 ? address : address.substring(0, anchor);
        final int question = withQuery.indexOf('?');
        final String plain = question < 0 ? withQuery : withQuery.substring(0, question);
        final String query = question < 0 ? "" : withQuery.substring(question + 1);
        final Matcher server = SERVER_FILE.matcher(plain);
        if (server.matches()) {
            String ref = null;
            for (final String parameter : query.split("&")) {
                if (parameter.startsWith("at=")) {
                    ref = URLDecoder.decode(parameter.substring(3), StandardCharsets.UTF_8)
                        .replaceFirst("^refs/(heads|tags)/", "");
                }
            }
            return Optional.of(new WebLocation(server.group(1) + "/scm/" + server.group(2).toLowerCase(Locale.ROOT)
                + "/" + server.group(3) + ".git", ref, decoded(server.group(4))));
        }
        final Matcher gitlab = GITLAB_FILE.matcher(plain);
        if (gitlab.matches()) {
            return Optional.of(new WebLocation(gitlab.group(1), gitlab.group(2), decoded(gitlab.group(3))));
        }
        final Matcher github = GITHUB_FILE.matcher(plain);
        if (github.matches()) {
            return Optional.of(new WebLocation(github.group(1), github.group(2), decoded(github.group(3))));
        }
        return Optional.empty();
    }

    /** Decodes the escapes of a path ({@code %20}); a plus stays a plus, as in paths of addresses. */
    private static String decoded(final String path) {
        return URLDecoder.decode(path.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    /** Turns {@code /scm/<project>/<repo>} into {@code /projects/<project>/repos/<repo>}. */
    private static String server(final String base) {
        final Matcher scm = Pattern.compile("^(https://[^/]+(?:/[^/]+)*?)/scm/([^/]+)/([^/]+)$").matcher(base);
        return scm.matches() ? scm.group(1) + "/projects/" + scm.group(2).toUpperCase(Locale.ROOT) + "/repos/"
            + scm.group(3) : base;
    }
}
