package de.kimmlingen.dddlens.domain.deployment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * How the tables of the environments are laid out: with few environments one column per environment; from
 * {@link #THRESHOLD} environments on they are turned, one row per environment, and the rows are grouped.
 * <p>
 * The groups come from what the model knows, the first rule that groups wins:
 * <ol>
 * <li>the cluster the deliveries go to, when at least two clusters are named or some environments have none;</li>
 * <li>the prefix of the name: the first named part of the pattern of the environments, otherwise the text before the
 * first {@code -}; a prefix that only one environment has is no group;</li>
 * <li>the folder of the delivery definitions, when all deliveries of an environment are defined in one folder.</li>
 * </ol>
 * Environments without a group of the rule come last, in one group without name. Without any rule that groups, there
 * is one group without name. The groups keep the order of the environments.
 *
 * @param rotated whether the environments are rows
 * @param basis   what the environments are grouped by
 * @param groups  the groups in order, each with its environments in order
 */
public record EnvironmentGroups(boolean rotated, Basis basis, List<Group> groups) {

    /** From this number of environments on, the tables have one row per environment. */
    public static final int THRESHOLD = 8;

    /**
     * Copies.
     *
     * @param rotated whether the environments are rows
     * @param basis   {@code null} becomes {@link Basis#NONE}
     * @param groups  {@code null} becomes empty
     */
    public EnvironmentGroups {
        basis = basis == null ? Basis.NONE : basis;
        groups = groups == null ? List.of() : List.copyOf(groups);
    }

    /**
     * Lays out the environments of the deliveries.
     *
     * @param model the deliveries
     * @return the layout
     */
    public static EnvironmentGroups of(final DeploymentModel model) {
        final List<Environment> environments = model.environments();
        final boolean rotated = environments.size() >= THRESHOLD;
        final Function<Environment, String> cluster = environment -> environment.cluster().isBlank() ? null
            : environment.cluster();
        if (groups(environments, cluster, false)) {
            return new EnvironmentGroups(rotated, Basis.CLUSTER, build(environments, cluster, false));
        }
        if (groups(environments, EnvironmentGroups::prefix, true)) {
            return new EnvironmentGroups(rotated, Basis.PREFIX, build(environments, EnvironmentGroups::prefix,
                true));
        }
        final Map<String, String> folders = folders(model);
        final Function<Environment, String> folder = environment -> folders.get(environment.id());
        if (groups(environments, folder, true)) {
            return new EnvironmentGroups(rotated, Basis.FOLDER, build(environments, folder, true));
        }
        return new EnvironmentGroups(rotated, Basis.NONE, environments.isEmpty() ? List.of()
            : List.of(new Group(null, environments.stream().map(Environment::id).toList())));
    }

    /**
     * The group of an environment.
     *
     * @param environment the name of the environment
     * @return its group; {@code null} if it is in none
     */
    public Group groupOf(final String environment) {
        return groups.stream().filter(group -> group.environments().contains(environment)).findFirst()
            .orElse(null);
    }

    /**
     * Whether the environments fall into several groups or one named group.
     *
     * @return {@code false} for a single group without name
     */
    public boolean grouped() {
        return groups.size() > 1 || groups.size() == 1 && Objects.nonNull(groups.getFirst().name());
    }

    /**
     * The prefix of the name of an environment: its first named part if the pattern names several, otherwise the
     * text before the first {@code -}.
     *
     * @param environment the environment
     * @return the prefix; {@code null} if the name has none
     */
    static String prefix(final Environment environment) {
        if (environment.parts().size() > 1) {
            return environment.parts().getFirst();
        }
        final int dash = environment.id().indexOf('-');
        return dash > 0 && dash < environment.id().length() - 1 ? environment.id().substring(0, dash) : null;
    }

    /** The folder of the definitions of the deliveries of each environment, where it is a single one. */
    private static Map<String, String> folders(final DeploymentModel model) {
        final Map<String, String> files = new LinkedHashMap<>();
        model.definitions().forEach(definition -> files.put(definition.name(), definition.origin().file()));
        final Map<String, Set<String>> perEnvironment = new LinkedHashMap<>();
        model.deliveries().forEach(delivery -> perEnvironment.computeIfAbsent(delivery.environment(),
            key -> new LinkedHashSet<>()).add(folder(files.get(delivery.definition()))));
        final Map<String, String> result = new LinkedHashMap<>();
        perEnvironment.forEach((environment, folders) -> result.put(environment, folders.size() == 1
            ? folders.iterator().next() : null));
        return result;
    }

    private static String folder(final String file) {
        if (file == null) {
            return null;
        }
        final String path = file.replace('\\', '/');
        final int slash = path.lastIndexOf('/');
        return slash > 0 ? path.substring(0, slash) : null;
    }

    /**
     * Whether a rule groups: at least two named groups, or one named group and environments without; with
     * {@code shared} a key only counts when at least two environments have it.
     */
    private static boolean groups(final List<Environment> environments, final Function<Environment, String> key,
            final boolean shared) {
        final Map<String, Integer> counts = counts(environments, key);
        final long named = counts.entrySet().stream().filter(entry -> entry.getKey() != null
            && (!shared || entry.getValue() > 1)).count();
        final boolean without = environments.stream().anyMatch(environment -> group(environment, key, counts,
            shared) == null);
        return named >= 2 || named == 1 && without;
    }

    private static Map<String, Integer> counts(final List<Environment> environments,
            final Function<Environment, String> key) {
        final Map<String, Integer> counts = new LinkedHashMap<>();
        environments.forEach(environment -> counts.merge(key.apply(environment), 1, Integer::sum));
        return counts;
    }

    private static String group(final Environment environment, final Function<Environment, String> key,
            final Map<String, Integer> counts, final boolean shared) {
        final String value = key.apply(environment);
        return value == null || shared && counts.getOrDefault(value, 0) < 2 ? null : value;
    }

    private static List<Group> build(final List<Environment> environments, final Function<Environment, String> key,
            final boolean shared) {
        final Map<String, Integer> counts = counts(environments, key);
        final Map<String, List<String>> named = new LinkedHashMap<>();
        final List<String> without = new ArrayList<>();
        for (final Environment environment : environments) {
            final String group = group(environment, key, counts, shared);
            if (group == null) {
                without.add(environment.id());
            } else {
                named.computeIfAbsent(group, ignored -> new ArrayList<>()).add(environment.id());
            }
        }
        final List<Group> result = new ArrayList<>();
        named.forEach((name, members) -> result.add(new Group(name, members)));
        if (!without.isEmpty()) {
            result.add(new Group(null, without));
        }
        return result;
    }

    /**
     * Environments shown together.
     *
     * @param name         the cluster, prefix or folder; {@code null} for the environments without
     * @param environments the names of the environments in order
     */
    public record Group(String name, List<String> environments) {

        /**
         * Copies.
         *
         * @param name         name or {@code null}
         * @param environments {@code null} becomes empty
         */
        public Group {
            environments = environments == null ? List.of() : List.copyOf(environments);
        }
    }

    /** What the environments are grouped by. */
    public enum Basis {

        /** Not grouped. */
        NONE,

        /** The cluster the deliveries go to. */
        CLUSTER,

        /** The prefix of the name. */
        PREFIX,

        /** The folder of the delivery definitions. */
        FOLDER
    }
}
