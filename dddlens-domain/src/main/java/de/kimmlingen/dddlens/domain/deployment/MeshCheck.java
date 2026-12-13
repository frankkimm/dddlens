package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.adapter.ClientResilience;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Rules of network and mesh at the connections of the system, checked in both directions against the calls the code
 * makes. Per environment and call:
 * <ul>
 * <li>rules of the connection to the called service (retries, time limit, mutual transport security) are noted; a
 * client that retries or limits the time itself as well adds {@link SystemFinding.Category#RETRY_DUPLICATED} or
 * {@link SystemFinding.Category#TIMEOUT_DUPLICATED};</li>
 * <li>permissions to call of the mesh and rules of the network are noted where they allow the call; where the called
 * or the calling side restricts calls and no rule allows this one,
 * {@link SystemFinding.Category#CALL_WITHOUT_PERMISSION}
 * follows;</li>
 * <li>a permission for a host outside, or a rule of the network towards another application, without a call from
 * the code adds {@link SystemFinding.Category#PERMISSION_WITHOUT_CALL}.</li>
 * </ul>
 */
public final class MeshCheck {

    /**
     * Checks the calls against the rendered deliveries.
     *
     * @param deliveries all deliveries; only the rendered ones count
     * @param calls      the calls of the system from the code
     * @return the rules at the connections and the findings
     */
    public Result check(final List<Delivery> deliveries, final List<Call> calls) {
        final Map<String, List<Resource>> byEnvironment = new LinkedHashMap<>();
        deliveries.stream().filter(delivery -> delivery.rendering() == Delivery.Rendering.RENDERED)
            .forEach(delivery -> byEnvironment.computeIfAbsent(delivery.environment(), key -> new ArrayList<>())
                .addAll(delivery.resources()));
        final List<MeshRule> rules = new ArrayList<>();
        final List<SystemFinding> findings = new ArrayList<>();
        byEnvironment.forEach((environment, resources) -> new Scope(environment, resources).check(calls, rules,
            findings));
        return new Result(rules, findings);
    }

    /**
     * The label of a connection in a diagram: the rules of the connection itself (retries, time limit, transport
     * security, hosts outside), each with the environments it holds in if it does not hold in all of them.
     *
     * @param rules all rules of the system
     * @param from  calling participant
     * @param to    called participant
     * @return the lines of the label, sorted; empty without rules of the connection
     */
    public static List<String> label(final List<MeshRule> rules, final String from, final String to) {
        final Set<String> environments = new TreeSet<>();
        rules.forEach(rule -> environments.add(rule.environment()));
        final Map<String, Set<String>> byText = new TreeMap<>();
        rules.stream().filter(rule -> rule.from().equals(from) && rule.to().equals(to)
            && (rule.kind() == Kind.CONNECTION || rule.kind() == Kind.EXTERNAL) && !rule.text().isEmpty())
            .forEach(rule -> byText.computeIfAbsent(rule.text(), key -> new TreeSet<>())
                .add(rule.environment()));
        final List<String> lines = new ArrayList<>();
        byText.forEach((text, in) -> lines.add(in.equals(environments) ? text : String.join(", ", in) + ": "
            + text));
        return lines;
    }

    /** The resources of one environment, seen from the applications. */
    private static final class Scope {

        private final String environment;
        private final List<Resource> resources;
        private final Map<String, List<Map<String, String>>> labels = new LinkedHashMap<>();
        private final Map<String, Set<String>> names = new LinkedHashMap<>();
        private final Map<String, String> namespaces = new LinkedHashMap<>();

        Scope(final String environment, final List<Resource> resources) {
            this.environment = environment;
            this.resources = resources;
            for (final Resource resource : resources) {
                if (resource.application() != null && resource.concept() instanceof ResourceConcept.Workload workload
                    && !workload.job()) {
                    labels.computeIfAbsent(resource.application(), key -> new ArrayList<>())
                        .add(workload.selectorLabels());
                    names.computeIfAbsent(resource.application(), key -> new LinkedHashSet<>(List.of(key)))
                        .add(resource.name());
                    namespaces.putIfAbsent(resource.application(), resource.namespace());
                }
            }
            for (final Resource resource : resources) {
                if (resource.concept() instanceof ResourceConcept.ServiceEndpoint endpoint) {
                    labels.forEach((application, sets) -> {
                        if (!endpoint.selector().isEmpty() && sets.stream().anyMatch(set -> set.entrySet()
                            .containsAll(endpoint.selector().entrySet()))) {
                            names.get(application).add(resource.name());
                        }
                    });
                }
            }
        }

        void check(final List<Call> calls, final List<MeshRule> rules, final List<SystemFinding> findings) {
            final Set<String> calledHosts = new LinkedHashSet<>();
            final Map<String, Set<String>> calledFrom = new LinkedHashMap<>();
            for (final Call call : calls) {
                final boolean callerHere = labels.containsKey(call.from());
                final boolean calledHere = labels.containsKey(call.to());
                if (!callerHere) {
                    continue;
                }
                calledFrom.computeIfAbsent(call.from(), key -> new LinkedHashSet<>()).add(call.to());
                // a service of the cluster is often named as the called participant, even if it is not delivered here
                final Set<String> targets = new LinkedHashSet<>(List.of(call.to()));
                if (calledHere) {
                    targets.addAll(names.get(call.to()));
                }
                call.hosts().stream().map(Scope::shortHost).forEach(targets::add);
                calledHosts.addAll(call.hosts());
                connection(call, targets, rules, findings);
                external(call, rules);
                if (calledHere) {
                    permission(call, rules, findings);
                }
                network(call, calledHere, rules, findings);
            }
            unused(calledHosts, calledFrom, findings);
        }

        /** Retries, time limit and transport security of the connection to the called service. */
        private void connection(final Call call, final Set<String> targets, final List<MeshRule> rules,
                final List<SystemFinding> findings) {
            for (final Resource resource : resources) {
                if (!(resource.concept() instanceof ResourceConcept.ConnectionRule rule) || rule.host().isEmpty()
                    || !targets.contains(shortHost(rule.host()))) {
                    continue;
                }
                final List<String> parts = new ArrayList<>();
                if (rule.retries() != null) {
                    parts.add(rule.retries().attempts() + " retries");
                }
                if (rule.timeout() != null) {
                    parts.add("timeout " + DurationText.of(rule.timeout()));
                }
                if (rule.tls() != null) {
                    parts.add("mTLS " + rule.tls());
                }
                final String key = key(resource);
                rules.add(new MeshRule(call.from(), call.to(), environment, Kind.CONNECTION, String.join(", ",
                    parts), key));
                final String subject = environment + " " + call.from() + " → " + call.to() + " " + key;
                if (rule.retries() != null && rule.retries().attempts() > 0 && call.resilience().retrying()) {
                    findings.add(SystemFinding.of(SystemFinding.Category.RETRY_DUPLICATED, call.from(), subject,
                        "The client of " + call.from() + " retries calls to " + call.to() + " " + call.resilience()
                            .retries() + " times and the mesh in " + environment + " retries them "
                            + rule.retries().attempts() + " times more (" + key + ")"));
                }
                if (rule.timeout() != null && call.resilience().timeout() != null) {
                    findings.add(SystemFinding.of(SystemFinding.Category.TIMEOUT_DUPLICATED, call.from(), subject,
                        "The client of " + call.from() + " limits calls to " + call.to() + " to "
                            + DurationText.of(call.resilience().timeout()) + " and the mesh in " + environment
                            + " to " + DurationText.of(rule.timeout()) + " (" + key + ")"));
                }
            }
        }

        /** A permission of the mesh for a host outside that the call goes to. */
        private void external(final Call call, final List<MeshRule> rules) {
            for (final Resource resource : resources) {
                if (resource.concept() instanceof ResourceConcept.ExternalAccess access && call.hosts().stream()
                    .anyMatch(host -> access.hosts().contains(host))) {
                    rules.add(new MeshRule(call.from(), call.to(), environment, Kind.EXTERNAL, String.join(", ",
                        access.hosts()) + (access.ports().isEmpty() ? "" : " " + String.join(", ", access.ports())),
                        key(resource)));
                }
            }
        }

        /** The permissions to call of the mesh at the called application. */
        private void permission(final Call call, final List<MeshRule> rules, final List<SystemFinding> findings) {
            boolean restricted = false;
            boolean allowed = false;
            for (final Resource resource : resources) {
                if (!(resource.concept() instanceof ResourceConcept.CallPermission permission)
                    || !"ALLOW".equalsIgnoreCase(permission.action()) || !selects(permission.selector(),
                        call.to())) {
                    continue;
                }
                restricted = true;
                if (permission.from().isEmpty() || permission.from().stream().anyMatch(source -> allows(source,
                    call.from()))) {
                    allowed = true;
                    rules.add(new MeshRule(call.from(), call.to(), environment, Kind.PERMISSION, permission.from()
                        .isEmpty() ? "all" : String.join(", ", permission.from()), key(resource)));
                }
            }
            if (restricted && !allowed) {
                findings.add(SystemFinding.of(SystemFinding.Category.CALL_WITHOUT_PERMISSION, call.from(),
                    environment + " " + call.from() + " → " + call.to(), "The code of " + call.from() + " calls "
                        + call.to() + ", but no permission of the mesh in " + environment + " allows it"));
            }
        }

        /** The rules of the network on the way out of the caller and into the called application. */
        private void network(final Call call, final boolean calledHere, final List<MeshRule> rules,
                final List<SystemFinding> findings) {
            boolean restricted = false;
            boolean allowed = false;
            for (final Resource resource : resources) {
                if (!(resource.concept() instanceof ResourceConcept.NetworkRule rule)) {
                    continue;
                }
                final List<String> peers;
                final String peer;
                if (selects(rule.selector(), call.from()) && !rule.egress().isEmpty()) {
                    peers = rule.egress();
                    peer = call.to();
                } else if (calledHere && selects(rule.selector(), call.to()) && !rule.ingress().isEmpty()) {
                    peers = rule.ingress();
                    peer = call.from();
                } else {
                    continue;
                }
                restricted = true;
                final List<String> matching = peers.stream().filter(entry -> reaches(entry, peer)).toList();
                if (!matching.isEmpty()) {
                    allowed = true;
                    rules.add(new MeshRule(call.from(), call.to(), environment, Kind.NETWORK, String.join(", ",
                        matching), key(resource)));
                }
            }
            if (restricted && !allowed) {
                findings.add(SystemFinding.of(SystemFinding.Category.CALL_WITHOUT_PERMISSION, call.from(),
                    environment + " " + call.from() + " → " + call.to() + " network", "The code of " + call.from()
                        + " calls " + call.to() + ", but no rule of the network in " + environment
                        + " lets the call pass"));
            }
        }

        /** Permissions for hosts outside and network rules towards applications that no call uses. */
        private void unused(final Set<String> calledHosts, final Map<String, Set<String>> calledFrom,
                final List<SystemFinding> findings) {
            for (final Resource resource : resources) {
                if (resource.concept() instanceof ResourceConcept.ExternalAccess access && access.hosts().stream()
                    .noneMatch(calledHosts::contains)) {
                    findings.add(SystemFinding.of(SystemFinding.Category.PERMISSION_WITHOUT_CALL, owner(resource),
                        environment + " " + key(resource), "The mesh in " + environment + " permits calls to "
                            + String.join(", ", access.hosts()) + " (" + key(resource) + "), but no code calls them"));
                }
                if (resource.concept() instanceof ResourceConcept.NetworkRule rule) {
                    labels.keySet().stream().filter(application -> selects(rule.selector(), application))
                        .forEach(application -> rule.egress().stream().map(this::application)
                            .filter(Objects::nonNull).filter(target -> !target.equals(application)
                                && !calledFrom.getOrDefault(application, Set.of()).contains(target))
                            .forEach(target -> findings.add(SystemFinding.of(
                                SystemFinding.Category.PERMISSION_WITHOUT_CALL, application, environment + " "
                                    + key(resource) + " " + target, "The network in " + environment + " lets "
                                    + application + " call " + target + " (" + key(resource)
                                    + "), but its code does not call it"))));
                }
            }
        }

        /** Whether the labels of a rule select the workloads of an application. */
        private boolean selects(final Map<String, String> selector, final String application) {
            return !selector.isEmpty() && labels.getOrDefault(application, List.of()).stream()
                .anyMatch(set -> set.entrySet().containsAll(selector.entrySet()));
        }

        /** Whether a source of a permission, e.g. {@code principal cluster.local/ns/shop/sa/order}, is the caller. */
        private boolean allows(final String source, final String caller) {
            final String namespace = namespaces.getOrDefault(caller, "");
            if (source.startsWith("namespace ")) {
                return source.substring("namespace ".length()).strip().equals(namespace);
            }
            final String text = source.toLowerCase(Locale.ROOT);
            return names.getOrDefault(caller, Set.of()).stream().anyMatch(name -> text.endsWith("/sa/"
                + name.toLowerCase(Locale.ROOT)));
        }

        /** Whether a peer of a network rule, e.g. {@code pods app=payment}, holds the workloads of an application. */
        private boolean reaches(final String peer, final String application) {
            if ("all".equals(peer) || !peer.contains("pods ")) {
                // a peer of namespaces or addresses alone is not checked against the applications
                return true;
            }
            // an application not delivered in the environment has no labels to compare: the rule may let it pass
            return !labels.containsKey(application) || selects(peerLabels(peer), application);
        }

        /** The application whose workloads a peer of a network rule selects; {@code null} if none or several. */
        private String application(final String peer) {
            if (!peer.contains("pods ")) {
                return null;
            }
            final Map<String, String> selector = peerLabels(peer);
            final List<String> found = labels.keySet().stream().filter(application -> selects(selector,
                application)).toList();
            return found.size() == 1 ? found.getFirst() : null;
        }

        private static Map<String, String> peerLabels(final String peer) {
            final String text = peer.substring(peer.indexOf("pods ") + "pods ".length()).split(" ")[0];
            final Map<String, String> result = new LinkedHashMap<>();
            for (final String pair : text.split(",")) {
                final int equals = pair.indexOf('=');
                if (equals > 0) {
                    result.put(pair.substring(0, equals).strip(), pair.substring(equals + 1).strip());
                }
            }
            return result;
        }

        private static String key(final Resource resource) {
            return resource.kind() + "/" + resource.name();
        }

        private static String owner(final Resource resource) {
            return resource.application() == null ? "" : resource.application();
        }

        /** The service of a host inside the cluster, e.g. {@code payment} of {@code payment.shop.svc}. */
        private static String shortHost(final String host) {
            return host.contains(".svc") || !host.contains(".") ? host.split("\\.")[0] : host;
        }
    }

    /**
     * A call of the system from the code.
     *
     * @param from       the calling application
     * @param to         the called application or external system
     * @param hosts      hosts the client names in its address; empty if unknown
     * @param resilience what the client does itself when the call fails or takes long
     */
    public record Call(String from, String to, List<String> hosts, ClientResilience resilience) {

        /**
         * Validates and copies.
         *
         * @param from       not {@code null}
         * @param to         not {@code null}
         * @param hosts      {@code null} becomes empty
         * @param resilience {@code null} becomes {@link ClientResilience#NONE}
         */
        public Call {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            hosts = hosts == null ? List.of() : List.copyOf(hosts);
            resilience = resilience == null ? ClientResilience.NONE : resilience;
        }
    }

    /**
     * The rules at the connections and the findings.
     *
     * @param rules    the rules
     * @param findings the findings
     */
    public record Result(List<MeshRule> rules, List<SystemFinding> findings) {

        /**
         * Copies.
         *
         * @param rules    {@code null} becomes empty
         * @param findings {@code null} becomes empty
         */
        public Result {
            rules = rules == null ? List.of() : List.copyOf(rules);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }

    /**
     * A rule at a connection between participants.
     *
     * @param from        calling participant
     * @param to          called participant or host
     * @param environment name of the environment
     * @param kind        kind of rule
     * @param text        short description, e.g. {@code 3 retries, timeout 2s}
     * @param resource    key of the resource that holds the rule
     */
    public record MeshRule(String from, String to, String environment, Kind kind, String text, String resource) {

        /**
         * Validates.
         *
         * @param from        not {@code null}
         * @param to          not {@code null}
         * @param environment not {@code null}
         * @param kind        not {@code null}
         * @param text        {@code null} becomes empty
         * @param resource    {@code null} becomes empty
         */
        public MeshRule {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(kind, "kind");
            text = text == null ? "" : text;
            resource = resource == null ? "" : resource;
        }
    }

    /** Kinds of rules at a connection. */
    public enum Kind {

        /** A permission to call. */
        PERMISSION,

        /** A permission to call something outside. */
        EXTERNAL,

        /** Retries, time limit or transport security of the connection. */
        CONNECTION,

        /** A rule of the network. */
        NETWORK
    }
}
