package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Proposes the packages directly below the base package as bounded contexts if the application is cut by its
 * subject first: at least two of them have layer packages of their own ({@code domain}, {@code application},
 * {@code infrastructure} …). An application cut by layers first, whose packages below the base package are layers
 * themselves, gets no proposal; neither does one cut by aggregates only, whose packages have no layers of their own.
 */
public final class PartitionRule {

    /** Names of packages that stand for a layer, not for a subject. */
    public static final Set<String> LAYERS = Set.of("domain", "model", "core", "application", "usecase", "usecases",
        "app", "adapter", "adapters", "infrastructure", "infra", "port", "ports", "api", "web", "rest", "persistence",
        "service", "services", "readmodel", "ui", "webui", "presentation", "interfaces", "config", "configuration");

    /** Fewest packages that make a proposal. */
    private static final int MIN_CONTEXTS = 2;

    /**
     * Result of the rule.
     *
     * @param partitions proposed bounded contexts, sorted by name; empty if the rule does not apply
     * @param reason     why nothing is proposed, or {@code null} with a proposal
     */
    public record Result(List<PartitionProposal> partitions, String reason) {

        /**
         * Copies the list.
         *
         * @param partitions proposals; {@code null} becomes empty
         * @param reason     reason or {@code null}
         */
        public Result {
            partitions = partitions == null ? List.of() : List.copyOf(partitions);
        }
    }

    /**
     * Applies the rule.
     *
     * @param basePackage base package of the application
     * @param types       all types of the application
     * @return the proposal or why there is none
     */
    public Result propose(final String basePackage, final Collection<TypeRef> types) {
        Objects.requireNonNull(basePackage, "basePackage");
        final String prefix = basePackage.isEmpty() ? "" : basePackage + ".";
        final Map<String, SortedSet<String>> layers = new TreeMap<>();
        boolean layersFirst = false;
        for (final TypeRef type : types) {
            final String packageName = type.packageName();
            if (!packageName.startsWith(prefix) || packageName.length() <= prefix.length()) {
                continue;
            }
            final String[] segments = packageName.substring(prefix.length()).split("\\.");
            final String top = segments[0];
            if (LAYERS.contains(top)) {
                layersFirst = true;
                continue;
            }
            layers.computeIfAbsent(top, key -> new TreeSet<>());
            for (int i = 1; i < segments.length; i++) {
                if (LAYERS.contains(segments[i])) {
                    layers.get(top).add(segments[i]);
                }
            }
        }
        final List<PartitionProposal> result = new ArrayList<>();
        layers.forEach((name, own) -> {
            if (!own.isEmpty()) {
                result.add(new PartitionProposal(name, name + "..", "own layer packages: " + String.join(", ", own)));
            }
        });
        if (result.size() >= MIN_CONTEXTS) {
            return new Result(result, null);
        }
        if (layersFirst) {
            return new Result(null, "cut by layers first");
        }
        return new Result(null, "fewer than two packages below the base package with layer packages of their own");
    }
}
