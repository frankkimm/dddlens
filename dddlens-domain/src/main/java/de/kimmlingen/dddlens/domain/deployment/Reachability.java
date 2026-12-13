package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Which operations of an application are reachable from outside, per environment, through which access. An access
 * (ingress, route, virtual service) leads with each rule to a service; the service selects workloads by their labels,
 * and the workloads belong to applications. The path of the rule, rewritten if the rule says so, selects the
 * operations of the application by prefix or exactly.
 * <ul>
 * <li>A rule whose service or whose workloads are not found adds
 * {@link SystemFinding.Category#ACCESS_WITHOUT_ENDPOINT}.</li>
 * <li>A rule whose path covers a path of management endpoints of the technologies, e.g. health or metrics, adds
 * {@link SystemFinding.Category#MANAGEMENT_ENDPOINT_EXPOSED}.</li>
 * </ul>
 */
public final class Reachability {

    private final List<String> managementPaths;

    /**
     * Creates the analysis.
     *
     * @param managementPaths path prefixes of management endpoints, each starting with a slash; {@code null} for
     *                        none
     */
    public Reachability(final List<String> managementPaths) {
        this.managementPaths = managementPaths == null ? List.of() : List.copyOf(managementPaths);
    }

    /**
     * Follows the accesses of the rendered deliveries to the applications and their operations.
     *
     * @param deliveries all deliveries; only the rendered ones count
     * @param operations the operations of each application, as {@code METHOD /path}
     * @return the paths from outside per application and environment with the findings
     */
    public Result analyse(final List<Delivery> deliveries, final Map<String, List<String>> operations) {
        final Map<String, List<Resource>> byEnvironment = new LinkedHashMap<>();
        deliveries.stream().filter(delivery -> delivery.rendering() == Delivery.Rendering.RENDERED)
            .forEach(delivery -> byEnvironment.computeIfAbsent(delivery.environment(), key -> new ArrayList<>())
                .addAll(delivery.resources()));
        final List<Reach> reaches = new ArrayList<>();
        final List<SystemFinding> findings = new ArrayList<>();
        byEnvironment.forEach((environment, resources) -> {
            for (final Resource resource : resources) {
                if (resource.concept() instanceof ResourceConcept.Access access) {
                    follow(environment, resource, access, resources, operations, reaches, findings);
                }
            }
        });
        return new Result(reaches, findings);
    }

    private void follow(final String environment, final Resource resource, final ResourceConcept.Access access,
            final List<Resource> resources, final Map<String, List<String>> operations, final List<Reach> reaches,
            final List<SystemFinding> findings) {
        final String key = resource.kind() + "/" + resource.name();
        for (final ResourceConcept.AccessRule rule : access.rules()) {
            final Set<String> applications = applications(rule.service(), resource, resources);
            if (applications.isEmpty()) {
                findings.add(SystemFinding.of(SystemFinding.Category.ACCESS_WITHOUT_ENDPOINT, owner(resource),
                    environment + " " + key + " " + rule.path(), "The access " + key + " in " + environment
                        + " leads with " + rule.path() + " to " + (rule.service() == null ? "no service"
                            : "the service " + rule.service()) + ", which selects no workload"));
                continue;
            }
            final String inner = rule.rewrite() == null || rule.rewrite().isBlank() ? rule.path() : rule.rewrite();
            final boolean management = managementPaths.stream().anyMatch(prefix -> covers(rule.exact(), inner,
                prefix));
            for (final String application : applications) {
                final List<String> reached = operations.getOrDefault(application, List.of()).stream()
                    .filter(operation -> reaches(rule.exact(), inner, path(operation))).toList();
                reaches.add(new Reach(application, environment, key, access.hosts(), rule.path(), reached,
                    management));
                if (management) {
                    findings.add(SystemFinding.of(SystemFinding.Category.MANAGEMENT_ENDPOINT_EXPOSED, application,
                        environment + " " + key + " " + rule.path(), "The access " + key + " in " + environment
                            + " makes management endpoints of " + application + " reachable from outside with "
                            + rule.path()));
                }
            }
        }
    }

    /** The applications of the workloads the service of a rule selects, in the namespace of the access. */
    private static Set<String> applications(final String service, final Resource access,
            final List<Resource> resources) {
        final Set<String> applications = new LinkedHashSet<>();
        if (service == null) {
            return applications;
        }
        for (final Resource candidate : resources) {
            if (!(candidate.concept() instanceof ResourceConcept.ServiceEndpoint endpoint)
                || !candidate.name().equals(service) || !sameNamespace(candidate, access)
                || endpoint.selector().isEmpty()) {
                continue;
            }
            for (final Resource workload : resources) {
                if (workload.concept() instanceof ResourceConcept.Workload concept && !concept.job()
                    && workload.application() != null && sameNamespace(workload, candidate)
                    && concept.selectorLabels().entrySet().containsAll(endpoint.selector().entrySet())) {
                    applications.add(workload.application());
                }
            }
        }
        return applications;
    }

    private static boolean sameNamespace(final Resource one, final Resource other) {
        return one.namespace().isEmpty() || other.namespace().isEmpty() || one.namespace().equals(other.namespace());
    }

    private static String owner(final Resource resource) {
        return resource.application() == null ? "" : resource.application();
    }

    /** The path of an operation written as {@code METHOD /path}. */
    private static String path(final String operation) {
        final int space = operation.indexOf(' ');
        return space < 0 ? operation : operation.substring(space + 1).strip();
    }

    /**
     * Tells whether a rule with its path, after rewriting, leads to a path of the application.
     *
     * @param exact    whether the rule matches exactly
     * @param rulePath the path of the rule after rewriting
     * @param path     the path of the operation
     * @return whether the operation is reached
     */
    static boolean reaches(final boolean exact, final String rulePath, final String path) {
        final String rule = normalized(rulePath);
        final String target = normalized(path);
        if (exact) {
            return rule.equals(target);
        }
        return "/".equals(rule) || target.equals(rule) || target.startsWith(rule + "/");
    }

    /** Whether a rule reaches paths below a prefix of management endpoints. */
    private static boolean covers(final boolean exact, final String inner, final String prefix) {
        final String management = normalized(prefix);
        final String path = normalized(inner);
        if (exact) {
            return path.equals(management) || path.startsWith(management + "/");
        }
        return "/".equals(path) || path.equals(management) || path.startsWith(management + "/")
            || management.startsWith(path + "/");
    }

    private static String normalized(final String path) {
        String result = path == null || path.isBlank() ? "/" : path.strip();
        if (!result.startsWith("/")) {
            result = "/" + result;
        }
        while (result.length() > 1 && result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /**
     * The paths from outside and the findings.
     *
     * @param reaches  the paths per application and environment
     * @param findings the findings
     */
    public record Result(List<Reach> reaches, List<SystemFinding> findings) {

        /**
         * Copies.
         *
         * @param reaches  {@code null} becomes empty
         * @param findings {@code null} becomes empty
         */
        public Result {
            reaches = reaches == null ? List.of() : List.copyOf(reaches);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }

    /**
     * One path of an access from outside to an application.
     *
     * @param application name of the application
     * @param environment name of the environment
     * @param access      key of the resource that grants the access
     * @param hosts       hosts of the access
     * @param path        path or prefix of the rule
     * @param operations  the operations of the application reached, as {@code METHOD /path}
     * @param management  whether the path leads to management endpoints
     */
    public record Reach(String application, String environment, String access, List<String> hosts, String path,
            List<String> operations, boolean management) {

        /**
         * Validates and copies.
         *
         * @param application not {@code null}
         * @param environment not {@code null}
         * @param access      not {@code null}
         * @param hosts       {@code null} becomes empty
         * @param path        not {@code null}
         * @param operations  {@code null} becomes empty
         * @param management  leads to management endpoints
         */
        public Reach {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(access, "access");
            Objects.requireNonNull(path, "path");
            hosts = hosts == null ? List.of() : List.copyOf(hosts);
            operations = operations == null ? List.of() : List.copyOf(operations);
        }
    }
}
