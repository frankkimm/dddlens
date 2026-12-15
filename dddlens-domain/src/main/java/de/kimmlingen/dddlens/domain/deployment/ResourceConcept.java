package de.kimmlingen.dddlens.domain.deployment;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a rendered resource means, in terms independent of the tool that describes it. The kind of the manifest stays
 * at the {@link Resource}.
 */
public sealed interface ResourceConcept {

    /**
     * Short lines that describe the resource on its card, at most two, e.g. image and replicas.
     *
     * @return the lines
     */
    List<String> lines();

    /**
     * An unchangeable copy of a map of texts with its keys in their natural order, so that the exports list them the
     * same way in every run; {@link Map#copyOf} keeps no order.
     *
     * @param map the map, or {@code null}
     * @return the sorted copy; empty for {@code null}
     */
    private static Map<String, String> sorted(final Map<String, String> map) {
        return map == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(map));
    }

    /**
     * The group the resource is shown in.
     *
     * @return the group
     */
    default ResourceGroup group() {
        return switch (this) {
            case Workload workload -> ResourceGroup.WORKLOAD;
            case Scaling scaling -> ResourceGroup.WORKLOAD;
            case Storage storage -> ResourceGroup.WORKLOAD;
            case ServiceEndpoint service -> ResourceGroup.ACCESS;
            case Access access -> ResourceGroup.ACCESS;
            case ConfigSource config -> ResourceGroup.CONFIGURATION;
            case SecretRef secret -> ResourceGroup.CONFIGURATION;
            case ConnectionRule rule -> ResourceGroup.NETWORK;
            case NetworkRule rule -> ResourceGroup.NETWORK;
            case CallPermission permission -> ResourceGroup.NETWORK;
            case ExternalAccess external -> ResourceGroup.NETWORK;
            case Described described -> described.in();
        };
    }

    /**
     * A running workload: containers from an image, scaled and probed.
     *
     * @param image          the image of the main container; {@code null} if none
     * @param replicas       number of replicas; {@code null} if not written
     * @param limits         resource limits by name, e.g. {@code memory=256Mi}
     * @param requests       resource requests by name
     * @param probes         the probes, each with kind, path and port
     * @param environment    the environment variables of the containers
     * @param mountedConfigs names of configurations and secrets mounted as files
     * @param selectorLabels the labels the workload's pods carry
     * @param job            whether it runs to completion instead of serving
     */
    record Workload(ImageRef image, Integer replicas, Map<String, String> limits, Map<String, String> requests,
            List<Probe> probes, List<EnvironmentEntry> environment, List<String> mountedConfigs,
            Map<String, String> selectorLabels, boolean job) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param image          image or {@code null}
         * @param replicas       replicas or {@code null}
         * @param limits         {@code null} becomes empty
         * @param requests       {@code null} becomes empty
         * @param probes         {@code null} becomes empty
         * @param environment    {@code null} becomes empty
         * @param mountedConfigs {@code null} becomes empty
         * @param selectorLabels {@code null} becomes empty
         * @param job            runs to completion
         */
        public Workload {
            limits = sorted(limits);
            requests = sorted(requests);
            probes = probes == null ? List.of() : List.copyOf(probes);
            environment = environment == null ? List.of() : List.copyOf(environment);
            mountedConfigs = mountedConfigs == null ? List.of() : List.copyOf(mountedConfigs);
            selectorLabels = sorted(selectorLabels);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            final List<String> result = new java.util.ArrayList<>();
            if (image != null) {
                result.add(image.nameWithState());
            }
            if (replicas != null) {
                result.add(replicas + (replicas == 1 ? " replica" : " replicas"));
            }
            return result;
        }

        /**
         * Returns the workload with other replicas, e.g. those of an autoscaler.
         *
         * @param scaled the replicas
         * @return the workload
         */
        public Workload withReplicas(final Integer scaled) {
            return new Workload(image, scaled, limits, requests, probes, environment, mountedConfigs,
                selectorLabels, job);
        }
    }

    /**
     * A probe of a container.
     *
     * @param kind kind, e.g. {@code liveness}
     * @param path path of an HTTP probe; {@code null} for others
     * @param port port as written; {@code null} if none
     */
    record Probe(String kind, String path, String port) {
    }

    /**
     * An environment variable of a container: a fixed value or a reference to a key of a secret or configuration.
     * The value of a secret is never read.
     *
     * @param name      name of the variable
     * @param value     fixed value; {@code null} for a reference
     * @param secretRef secret and key; {@code null} unless from a secret
     * @param configRef configuration and key; {@code null} unless from a configuration
     */
    record EnvironmentEntry(String name, String value, KeyRef secretRef, KeyRef configRef) {

        /**
         * Validates.
         *
         * @param name      not {@code null}
         * @param value     value or {@code null}
         * @param secretRef reference or {@code null}
         * @param configRef reference or {@code null}
         */
        public EnvironmentEntry {
            Objects.requireNonNull(name, "name");
        }
    }

    /**
     * A key of a named secret or configuration.
     *
     * @param name name of the secret or configuration
     * @param key  key; {@code null} for all keys
     */
    record KeyRef(String name, String key) {
    }

    /**
     * A service that forwards to the workloads its selector matches.
     *
     * @param selector labels of the pods it forwards to
     * @param ports    its ports
     */
    record ServiceEndpoint(Map<String, String> selector, List<ServicePort> ports) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param selector {@code null} becomes empty
         * @param ports    {@code null} becomes empty
         */
        public ServiceEndpoint {
            selector = sorted(selector);
            ports = ports == null ? List.of() : List.copyOf(ports);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return ports.isEmpty() ? List.of() : List.of("ports " + String.join(", ", ports.stream()
                .map(port -> port.port() + (port.target() == null || port.target().equals(String.valueOf(
                    port.port())) ? "" : "→" + port.target())).toList()));
        }
    }

    /**
     * A port of a service.
     *
     * @param name   name; {@code null} if none
     * @param port   the port
     * @param target the port of the pods; {@code null} for the same
     */
    record ServicePort(String name, int port, String target) {
    }

    /**
     * Access from outside: a route, an ingress or the route of a gateway.
     *
     * @param kind    kind of access
     * @param hosts   hosts
     * @param rules   rules from paths to services
     * @param gateway gateway the access is bound to; {@code null} for none
     * @param retries retries of the access; {@code null} for none
     * @param timeout time limit; {@code null} for none
     */
    record Access(AccessKind kind, List<String> hosts, List<AccessRule> rules, String gateway, Retries retries,
            Duration timeout) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param kind    not {@code null}
         * @param hosts   {@code null} becomes empty
         * @param rules   {@code null} becomes empty
         * @param gateway gateway or {@code null}
         * @param retries retries or {@code null}
         * @param timeout time limit or {@code null}
         */
        public Access {
            Objects.requireNonNull(kind, "kind");
            hosts = hosts == null ? List.of() : List.copyOf(hosts);
            rules = rules == null ? List.of() : List.copyOf(rules);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            final List<String> result = new java.util.ArrayList<>();
            if (gateway != null) {
                result.add("gateway " + gateway);
            } else if (!hosts.isEmpty()) {
                result.add(String.join(", ", hosts));
            }
            if (!rules.isEmpty()) {
                result.add(String.join(", ", rules.stream().map(AccessRule::path).distinct().toList()));
            }
            return result;
        }
    }

    /** Kinds of access from outside. */
    enum AccessKind {

        /** A route of the platform. */
        ROUTE,

        /** An ingress. */
        INGRESS,

        /** A route through a gateway of the mesh. */
        GATEWAY_ROUTE
    }

    /**
     * A rule of an access.
     *
     * @param path    path or prefix; {@code /} for all
     * @param exact   whether the path must match exactly
     * @param service service the rule leads to; {@code null} if unknown
     * @param port    port of the service; {@code null} if unknown
     * @param rewrite path the prefix is rewritten to; {@code null} for none
     */
    record AccessRule(String path, boolean exact, String service, String port, String rewrite) {

        /**
         * Validates.
         *
         * @param path    {@code null} or blank becomes {@code /}
         * @param exact   exact match
         * @param service service or {@code null}
         * @param port    port or {@code null}
         * @param rewrite rewrite or {@code null}
         */
        public AccessRule {
            path = path == null || path.isBlank() ? "/" : path;
        }
    }

    /**
     * Retries of the mesh or of an access.
     *
     * @param attempts   number of attempts
     * @param conditions conditions on which to retry; {@code null} if not written
     */
    record Retries(int attempts, String conditions) {
    }

    /**
     * A configuration: keys with values.
     *
     * @param keys the keys with their values, values longer than 200 characters shortened
     */
    record ConfigSource(Map<String, String> keys) implements ResourceConcept {

        /** Longest value kept. */
        public static final int LONGEST_VALUE = 200;

        /**
         * Copies and shortens.
         *
         * @param keys {@code null} becomes empty
         */
        public ConfigSource {
            final Map<String, String> copy = new java.util.TreeMap<>();
            if (keys != null) {
                keys.forEach((key, value) -> copy.put(key, value == null ? "" : value.length() > LONGEST_VALUE
                    ? value.substring(0, LONGEST_VALUE) + "…" : value));
            }
            keys = java.util.Collections.unmodifiableMap(copy);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return List.of(keys.size() + (keys.size() == 1 ? " key" : " keys"));
        }
    }

    /**
     * A secret, or the reference to one kept in a vault: only its keys, never its values.
     *
     * @param keys      the names of its keys
     * @param store     per key the place in the vault it is read from; empty for a secret of the cluster
     * @param extracted number of entries of the vault whose keys are all taken over, without naming them
     */
    record SecretRef(List<String> keys, Map<String, String> store, int extracted) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param keys      {@code null} becomes empty
         * @param store     {@code null} becomes empty
         * @param extracted not negative
         */
        public SecretRef {
            keys = keys == null ? List.of() : keys.stream().sorted().distinct().toList();
            store = store == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(store));
            if (extracted < 0) {
                throw new IllegalArgumentException("extracted must not be negative");
            }
        }

        /**
         * A secret with named keys only.
         *
         * @param keys  {@code null} becomes empty
         * @param store {@code null} becomes empty
         */
        public SecretRef(final List<String> keys, final Map<String, String> store) {
            this(keys, store, 0);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            final List<String> parts = new java.util.ArrayList<>();
            if (!keys.isEmpty() || extracted == 0) {
                parts.add(keys.size() + (keys.size() == 1 ? " key" : " keys"));
            }
            if (extracted > 0) {
                parts.add("all keys of " + extracted + (extracted == 1 ? " entry" : " entries"));
            }
            return List.of(String.join(" and ", parts) + (store.isEmpty() ? "" : " from a vault"));
        }
    }

    /**
     * A rule of the network: whom the selected pods may reach or be reached from.
     *
     * @param selector labels of the pods the rule applies to
     * @param ingress  allowed sources
     * @param egress   allowed targets
     */
    record NetworkRule(Map<String, String> selector, List<String> ingress, List<String> egress)
            implements ResourceConcept {

        /**
         * Copies.
         *
         * @param selector {@code null} becomes empty
         * @param ingress  {@code null} becomes empty
         * @param egress   {@code null} becomes empty
         */
        public NetworkRule {
            selector = sorted(selector);
            ingress = ingress == null ? List.of() : List.copyOf(ingress);
            egress = egress == null ? List.of() : List.copyOf(egress);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return List.of(ingress.size() + " in, " + egress.size() + " out");
        }
    }

    /**
     * A permission to call the selected workloads.
     *
     * @param selector labels of the pods called
     * @param from     principals or namespaces allowed
     * @param paths    paths allowed; empty for all
     * @param methods  methods allowed; empty for all
     * @param action   e.g. {@code ALLOW}
     */
    record CallPermission(Map<String, String> selector, List<String> from, List<String> paths, List<String> methods,
            String action) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param selector {@code null} becomes empty
         * @param from     {@code null} becomes empty
         * @param paths    {@code null} becomes empty
         * @param methods  {@code null} becomes empty
         * @param action   {@code null} becomes {@code ALLOW}
         */
        public CallPermission {
            selector = sorted(selector);
            from = from == null ? List.of() : List.copyOf(from);
            paths = paths == null ? List.of() : List.copyOf(paths);
            methods = methods == null ? List.of() : List.copyOf(methods);
            action = action == null || action.isBlank() ? "ALLOW" : action;
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return List.of(action.toLowerCase(java.util.Locale.ROOT) + (from.isEmpty() ? "" : " from "
                + String.join(", ", from)));
        }
    }

    /**
     * A permission to call something outside the mesh.
     *
     * @param hosts    hosts
     * @param ports    ports
     * @param location {@code external} or {@code internal}
     */
    record ExternalAccess(List<String> hosts, List<String> ports, String location) implements ResourceConcept {

        /**
         * Copies.
         *
         * @param hosts    {@code null} becomes empty
         * @param ports    {@code null} becomes empty
         * @param location location or {@code null}
         */
        public ExternalAccess {
            hosts = hosts == null ? List.of() : List.copyOf(hosts);
            ports = ports == null ? List.of() : List.copyOf(ports);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return List.of(String.join(", ", hosts));
        }
    }

    /**
     * A rule of the mesh for the connections to a host: retries, time limit, transport security.
     *
     * @param host    host the rule applies to
     * @param retries retries; {@code null} for none
     * @param timeout time limit; {@code null} for none
     * @param tls     mode of mutual transport security; {@code null} if not set
     * @param subsets names of subsets
     */
    record ConnectionRule(String host, Retries retries, Duration timeout, String tls, List<String> subsets)
            implements ResourceConcept {

        /**
         * Copies.
         *
         * @param host    {@code null} becomes empty
         * @param retries retries or {@code null}
         * @param timeout time limit or {@code null}
         * @param tls     mode or {@code null}
         * @param subsets {@code null} becomes empty
         */
        public ConnectionRule {
            host = host == null ? "" : host;
            subsets = subsets == null ? List.of() : List.copyOf(subsets);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            final List<String> result = new java.util.ArrayList<>();
            if (!host.isEmpty()) {
                result.add(host);
            }
            final List<String> parts = new java.util.ArrayList<>();
            if (retries != null) {
                parts.add(retries.attempts() + " retries");
            }
            if (timeout != null) {
                parts.add("timeout " + DurationText.of(timeout));
            }
            if (tls != null) {
                parts.add("mTLS " + tls.toLowerCase(java.util.Locale.ROOT));
            }
            if (!parts.isEmpty()) {
                result.add(String.join(", ", parts));
            }
            return result;
        }
    }

    /**
     * Storage claimed by a workload.
     *
     * @param claim     name of the claim
     * @param size      size; {@code null} if not written
     * @param mountPath path the workload mounts it at; {@code null} if unknown
     */
    record Storage(String claim, String size, String mountPath) implements ResourceConcept {

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            final List<String> result = new java.util.ArrayList<>();
            if (size != null) {
                result.add(size);
            }
            if (mountPath != null) {
                result.add(mountPath);
            }
            return result;
        }
    }

    /**
     * Scaling of a workload between bounds.
     *
     * @param target name of the scaled workload
     * @param min    least replicas; {@code null} if not written
     * @param max    most replicas; {@code null} if not written
     */
    record Scaling(String target, Integer min, Integer max) implements ResourceConcept {

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return List.of((min == null ? "?" : min) + "–" + (max == null ? "?" : max) + " replicas");
        }
    }

    /**
     * Any other resource with lines that describe it, the names of the resources it refers to and the group it is
     * shown in.
     *
     * @param described  the lines
     * @param references names of the resources it refers to
     * @param in         the group; {@code null} becomes {@link ResourceGroup#OTHER}
     */
    record Described(List<String> described, List<String> references, ResourceGroup in)
            implements ResourceConcept {

        /**
         * Copies.
         *
         * @param described  {@code null} becomes empty
         * @param references {@code null} becomes empty
         * @param in         group or {@code null}
         */
        public Described {
            described = described == null ? List.of() : described.stream().limit(2).toList();
            references = references == null ? List.of() : List.copyOf(references);
            in = in == null ? ResourceGroup.OTHER : in;
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public List<String> lines() {
            return described;
        }
    }
}
