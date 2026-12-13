package de.kimmlingen.dddlens.domain.source;

import java.net.URI;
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

    /** Turns {@code /scm/<project>/<repo>} into {@code /projects/<project>/repos/<repo>}. */
    private static String server(final String base) {
        final Matcher scm = Pattern.compile("^(https://[^/]+(?:/[^/]+)*?)/scm/([^/]+)/([^/]+)$").matcher(base);
        return scm.matches() ? scm.group(1) + "/projects/" + scm.group(2).toUpperCase(Locale.ROOT) + "/repos/"
            + scm.group(3) : base;
    }
}
