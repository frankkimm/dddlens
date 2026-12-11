package de.kimmlingen.dddlens.domain.frontend;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Proposes the entry of a frontend in the workspace from what its project shows: the descriptions of interfaces the
 * scripts of {@code package.json} generate clients from, and the prefixes of {@code proxy.conf.json} with the
 * application whose HTTP port the target of the proxy names. A prefix whose port fits no application or more than
 * one gets none; the user chooses it.
 */
public final class FrontendDetection {

    /** Generators of clients and the options that name the description they read. */
    private static final Map<String, List<String>> GENERATORS = Map.of(
        "openapi-typescript", List.of(),
        "openapi-generator-cli", List.of("-i", "--input-spec"),
        "openapi-generator", List.of("-i", "--input-spec"),
        "ng-openapi-gen", List.of("-i", "--input"),
        "orval", List.of("--input"));

    /**
     * What the project of a frontend shows.
     *
     * @param framework the framework, e.g. {@code angular}; {@code null} if no frontend is recognised
     * @param scripts   the scripts of {@code package.json} by name
     * @param proxy     the entries of {@code proxy.conf.json}: context, target and the replacement of the context
     *                  ({@code null} if it is kept)
     */
    public record Folder(String framework, Map<String, String> scripts, List<ProxyEntry> proxy) {

        /**
         * Copies the components.
         *
         * @param framework any
         * @param scripts   {@code null} becomes empty
         * @param proxy     {@code null} becomes empty
         */
        public Folder {
            scripts = scripts == null ? Map.of() : Map.copyOf(scripts);
            proxy = proxy == null ? List.of() : List.copyOf(proxy);
        }
    }

    /**
     * An entry of a proxy configuration.
     *
     * @param context the prefix of the addresses, e.g. {@code /api/core}
     * @param target  where it goes, e.g. {@code http://localhost:8081}
     * @param rewrite what the prefix becomes; {@code null} if it is kept
     */
    public record ProxyEntry(String context, String target, String rewrite) {

        /**
         * Validates the components.
         *
         * @param context not {@code null}
         * @param target  any
         * @param rewrite any
         */
        public ProxyEntry {
            Objects.requireNonNull(context, "context");
        }
    }

    /**
     * A proposed prefix.
     *
     * @param prefix      the prefix
     * @param application the application that serves it; {@code null} if the port fits none or more than one
     * @param rewrite     what the prefix becomes; {@code null} if it is kept
     * @param target      the target of the proxy, for the user to choose
     */
    public record PrefixProposal(String prefix, String application, String rewrite, String target) {
    }

    /**
     * A proposed frontend.
     *
     * @param framework the framework recognised
     * @param apis      the descriptions of interfaces, relative to the project of the frontend
     * @param prefixes  the prefixes with their applications
     */
    public record Proposal(String framework, List<String> apis, List<PrefixProposal> prefixes) {
    }

    /**
     * Proposes the entry of a frontend.
     *
     * @param folder the project of the frontend
     * @param ports  the HTTP port of each application of the workspace, as far as known
     * @return the proposal; {@code null} if the project is no frontend
     */
    public Proposal propose(final Folder folder, final Map<String, Integer> ports) {
        if (folder.framework() == null) {
            return null;
        }
        final Set<String> apis = new LinkedHashSet<>();
        folder.scripts().values().forEach(script -> apis.addAll(descriptions(script)));
        final List<PrefixProposal> prefixes = new ArrayList<>();
        for (final ProxyEntry entry : folder.proxy()) {
            final Integer port = port(entry.target());
            final List<String> serving = port == null ? List.of() : ports.entrySet().stream()
                .filter(application -> port.equals(application.getValue())).map(Map.Entry::getKey).toList();
            prefixes.add(new PrefixProposal(entry.context(), serving.size() == 1 ? serving.getFirst() : null,
                entry.rewrite(), entry.target()));
        }
        return new Proposal(folder.framework(), List.copyOf(apis), prefixes);
    }

    /**
     * The descriptions of interfaces a script generates clients from.
     *
     * @param script the command line of a script, also several joined with {@code &&}
     * @return the descriptions as named there
     */
    static List<String> descriptions(final String script) {
        final List<String> found = new ArrayList<>();
        for (final String command : script.split("&&|;|\\|\\|")) {
            final List<String> words = List.of(command.trim().split("\\s+"));
            for (int index = 0; index < words.size(); index++) {
                final List<String> options = GENERATORS.get(program(words.get(index)));
                if (options == null) {
                    continue;
                }
                if (options.isEmpty()) {
                    // the description is the first argument that is no option
                    words.stream().skip(index + 1L).filter(word -> !word.startsWith("-")).findFirst()
                        .filter(FrontendDetection::description).ifPresent(found::add);
                } else {
                    for (int option = index + 1; option < words.size() - 1; option++) {
                        if (options.contains(words.get(option)) && description(words.get(option + 1))) {
                            found.add(words.get(option + 1));
                        }
                    }
                }
            }
        }
        return found;
    }

    /** The name of a program without its folder, e.g. {@code openapi-typescript} of {@code ./bin/openapi-typescript}. */
    private static String program(final String word) {
        return word.substring(Math.max(word.lastIndexOf('/'), word.lastIndexOf('\\')) + 1);
    }

    private static boolean description(final String word) {
        final String lower = word.toLowerCase(Locale.ROOT);
        return lower.endsWith(".yaml") || lower.endsWith(".yml") || lower.endsWith(".json");
    }

    /** The port of a target of a proxy, e.g. 8081 of {@code http://localhost:8081}; 80 or 443 without one. */
    static Integer port(final String target) {
        if (target == null || target.isBlank()) {
            return null;
        }
        try {
            final URI uri = URI.create(target.trim());
            if (uri.getPort() > 0) {
                return uri.getPort();
            }
            return "https".equals(uri.getScheme()) ? 443 : "http".equals(uri.getScheme()) ? 80 : null;
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }
}
