package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * How the applications of the workspace are delivered: the definitions read, the environments, the deliveries with
 * their resources, the icons of the kinds used and what the run learned from them. Empty if the workspace names no
 * deliveries.
 *
 * @param definitions  the definitions read, in the order they were found
 * @param environments the environments, sorted
 * @param deliveries   the deliveries, sorted
 * @param icons        the icons of the kinds of the resources, by kind
 * @param properties   per application the values of its configuration properties per environment
 * @param reachability the operations reachable from outside, per environment
 * @param meshRules    the rules of network and mesh at the connections of the system
 */
public record DeploymentModel(List<DeliveryDefinition> definitions, List<Environment> environments,
        List<Delivery> deliveries, Map<String, ResourceIcon> icons, List<PropertyValues> properties,
        List<Reachability.Reach> reachability, List<MeshCheck.MeshRule> meshRules) {

    /** No deliveries. */
    public static final DeploymentModel NONE = new DeploymentModel(null, null, null, null, null, null, null);

    /**
     * Copies and sorts.
     *
     * @param definitions  {@code null} becomes empty
     * @param environments {@code null} becomes empty
     * @param deliveries   {@code null} becomes empty
     * @param icons        {@code null} becomes empty
     * @param properties   {@code null} becomes empty
     * @param reachability {@code null} becomes empty
     * @param meshRules    {@code null} becomes empty
     */
    public DeploymentModel {
        definitions = definitions == null ? List.of() : List.copyOf(definitions);
        environments = environments == null ? List.of() : environments.stream().distinct().sorted().toList();
        deliveries = deliveries == null ? List.of() : deliveries.stream().sorted().toList();
        icons = icons == null ? Map.of() : java.util.Collections.unmodifiableMap(new TreeMap<>(icons));
        properties = properties == null ? List.of() : List.copyOf(properties);
        reachability = reachability == null ? List.of() : List.copyOf(reachability);
        meshRules = meshRules == null ? List.of() : List.copyOf(meshRules);
    }

    /**
     * Whether there is anything to show.
     *
     * @return {@code true} without definitions and deliveries
     */
    public boolean isEmpty() {
        return definitions.isEmpty() && deliveries.isEmpty();
    }

    /**
     * The deliveries of an application in an environment.
     *
     * @param environment name of the environment
     * @param application name of the application
     * @return the deliveries
     */
    public List<Delivery> deliveries(final String environment, final String application) {
        return deliveries.stream().filter(delivery -> delivery.environment().equals(environment)
            && delivery.delivers(application)).toList();
    }

    /**
     * The applications delivered in each environment, in the order of the environments and then of the names.
     *
     * @return pairs of environment and application
     */
    public List<Placement> placements() {
        final java.util.Set<Placement> result = new java.util.LinkedHashSet<>();
        environments.forEach(environment -> deliveries.stream()
            .filter(delivery -> delivery.environment().equals(environment.id()))
            .flatMap(delivery -> delivery.applications().stream()).sorted()
            .forEach(application -> result.add(new Placement(environment.id(), application))));
        return List.copyOf(result);
    }

    /**
     * An application delivered in an environment.
     *
     * @param environment name of the environment
     * @param application name of the application
     */
    public record Placement(String environment, String application) {
    }

    /**
     * An environment by name.
     *
     * @param id name
     * @return the environment, if known
     */
    public Optional<Environment> environment(final String id) {
        return environments.stream().filter(environment -> environment.id().equals(id)).findFirst();
    }

    /**
     * Returns the model with other deliveries.
     *
     * @param changed the deliveries
     * @return the model
     */
    public DeploymentModel withDeliveries(final List<Delivery> changed) {
        return new DeploymentModel(definitions, environments, changed, icons, properties, reachability, meshRules);
    }

    /**
     * Returns the model with the values of the configuration, the reachability and the rules of the mesh.
     *
     * @param values per application the values of its properties
     * @param reach  operations reachable from outside
     * @param rules  rules at the connections
     * @return the model
     */
    public DeploymentModel withAnalyses(final List<PropertyValues> values, final List<Reachability.Reach> reach,
            final List<MeshCheck.MeshRule> rules) {
        return new DeploymentModel(definitions, environments, deliveries, icons, values, reach, rules);
    }
}
