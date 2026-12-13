package de.kimmlingen.dddlens.adapter.out.deployment.kubernetes;

import de.kimmlingen.dddlens.adapter.out.deployment.Icons;
import de.kimmlingen.dddlens.adapter.out.deployment.Trees;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceGroup;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import de.kimmlingen.dddlens.spi.deployment.ResourceDocument;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Interprets the resources of Kubernetes – workloads, services, ingresses, configurations, secrets, claims, network
 * policies, autoscalers and disruption budgets – and those of the common operators for external secrets and
 * monitoring.
 */
public final class KubernetesExtension implements DeploymentExtension {

    /** Kinds this extension interprets and has icons for. */
    public static final List<String> KINDS = List.of("Deployment", "StatefulSet", "DaemonSet", "ReplicaSet", "Job",
        "CronJob", "Pod", "Service", "Ingress", "ConfigMap", "Secret", "ExternalSecret", "PersistentVolumeClaim",
        "NetworkPolicy", "HorizontalPodAutoscaler", "PodDisruptionBudget", "ServiceAccount", "Role", "RoleBinding",
        "ServiceMonitor", "PodMonitor", "PrometheusRule");

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn("kubernetes", ExtensionKind.DEPLOYMENT);
    }

    /** {@inheritDoc}. */
    @Override
    public Optional<ConceptFact> interpret(final ResourceDocument document) {
        final Object spec = document.at("spec");
        return Optional.ofNullable(switch (document.kind()) {
            case "Deployment", "StatefulSet", "ReplicaSet" -> PodTemplates.workload(YamlDocuments.at(spec,
                "template", "spec"), Trees.number(spec, "replicas") == null ? Integer.valueOf(1)
                    : Trees.number(spec, "replicas"), Trees.texts(spec, "selector", "matchLabels"), false);
            case "DaemonSet" -> PodTemplates.workload(YamlDocuments.at(spec, "template", "spec"), null,
                Trees.texts(spec, "selector", "matchLabels"), false);
            case "Job" -> PodTemplates.workload(YamlDocuments.at(spec, "template", "spec"), null, Map.of(), true);
            case "CronJob" -> PodTemplates.workload(YamlDocuments.at(spec, "jobTemplate", "spec", "template",
                "spec"), null, Map.of(), true);
            case "Pod" -> PodTemplates.workload(spec, 1, Trees.texts(document.content(), "metadata", "labels"),
                false);
            case "Service" -> service(spec);
            case "Ingress" -> ingress(spec);
            case "ConfigMap" -> new ConceptFact(new ResourceConcept.ConfigSource(Trees.texts(document.content(),
                "data")), List.of());
            case "Secret" -> secret(document);
            case "ExternalSecret" -> externalSecret(spec, document.name());
            case "PersistentVolumeClaim" -> new ConceptFact(new ResourceConcept.Storage(document.name(),
                YamlDocuments.text(spec, "resources", "requests", "storage"), null), List.of());
            case "NetworkPolicy" -> networkPolicy(spec);
            case "HorizontalPodAutoscaler" -> scaling(spec);
            case "PodDisruptionBudget" -> described(ResourceGroup.OTHER, List.of(budget(spec)), List.of());
            case "ServiceAccount", "Role", "RoleBinding" -> described(ResourceGroup.OTHER, List.of(), List.of());
            case "ServiceMonitor", "PodMonitor" -> described(ResourceGroup.OBSERVATION, monitored(spec),
                List.of());
            case "PrometheusRule" -> described(ResourceGroup.OBSERVATION, alerts(spec), List.of());
            default -> null;
        });
    }

    /** {@inheritDoc}. */
    @Override
    public List<IconFact> icons() {
        return Icons.of(KINDS);
    }

    private static ConceptFact service(final Object spec) {
        final List<ResourceConcept.ServicePort> ports = new ArrayList<>();
        for (final Object port : YamlDocuments.list(spec, "ports")) {
            final Integer number = Trees.number(port, "port");
            if (number != null) {
                ports.add(new ResourceConcept.ServicePort(YamlDocuments.text(port, "name"), number,
                    YamlDocuments.text(port, "targetPort")));
            }
        }
        return new ConceptFact(new ResourceConcept.ServiceEndpoint(Trees.texts(spec, "selector"), ports), List.of());
    }

    private static ConceptFact ingress(final Object spec) {
        final List<String> hosts = new ArrayList<>();
        final List<ResourceConcept.AccessRule> rules = new ArrayList<>();
        final Set<String> references = new LinkedHashSet<>();
        for (final Object rule : YamlDocuments.list(spec, "rules")) {
            final String host = YamlDocuments.text(rule, "host");
            if (host != null && !hosts.contains(host)) {
                hosts.add(host);
            }
            for (final Object path : YamlDocuments.list(rule, "http", "paths")) {
                final String service = YamlDocuments.text(path, "backend", "service", "name");
                final String port = Optional.ofNullable(YamlDocuments.text(path, "backend", "service", "port",
                    "number")).orElse(YamlDocuments.text(path, "backend", "service", "port", "name"));
                rules.add(new ResourceConcept.AccessRule(Optional.ofNullable(YamlDocuments.text(path, "path"))
                    .orElse("/"), "Exact".equals(YamlDocuments.text(path, "pathType")), service, port, null));
                if (service != null) {
                    references.add("Service/" + service);
                }
            }
        }
        return new ConceptFact(new ResourceConcept.Access(ResourceConcept.AccessKind.INGRESS, hosts, rules,
            YamlDocuments.text(spec, "ingressClassName"), null, null), List.copyOf(references));
    }

    private static ConceptFact secret(final ResourceDocument document) {
        final Set<String> keys = new LinkedHashSet<>(Trees.keys(document.content(), "data"));
        keys.addAll(Trees.keys(document.content(), "stringData"));
        return new ConceptFact(new ResourceConcept.SecretRef(List.copyOf(keys), Map.of()), List.of());
    }

    private static ConceptFact externalSecret(final Object spec, final String name) {
        final List<String> keys = new ArrayList<>();
        for (final Object entry : YamlDocuments.list(spec, "data")) {
            final String key = YamlDocuments.text(entry, "secretKey");
            if (key != null) {
                keys.add(key);
            }
        }
        final Map<String, String> store = Trees.entry("store", YamlDocuments.text(spec, "secretStoreRef", "name"));
        final String kind = YamlDocuments.text(spec, "secretStoreRef", "kind");
        if (kind != null) {
            store.put("kind", kind);
        }
        final String target = Optional.ofNullable(YamlDocuments.text(spec, "target", "name")).orElse(name);
        // dataFrom takes over all keys of an entry of the vault; which ones only the vault knows
        final int extracted = YamlDocuments.list(spec, "dataFrom").size();
        return new ConceptFact(new ResourceConcept.SecretRef(keys, store, extracted), List.of("Secret/" + target));
    }

    private static ConceptFact networkPolicy(final Object spec) {
        return new ConceptFact(new ResourceConcept.NetworkRule(Trees.texts(spec, "podSelector", "matchLabels"),
            peers(spec, "ingress", "from"), peers(spec, "egress", "to")), List.of());
    }

    /** Describes the peers of the rules of a network policy, e.g. {@code pods app=payment}. */
    private static List<String> peers(final Object spec, final String direction, final String side) {
        final List<String> result = new ArrayList<>();
        for (final Object rule : YamlDocuments.list(spec, direction)) {
            final List<?> peers = YamlDocuments.list(rule, side);
            if (peers.isEmpty()) {
                result.add("all");
            }
            for (final Object peer : peers) {
                final List<String> parts = new ArrayList<>();
                final Map<String, String> namespaces = Trees.texts(peer, "namespaceSelector", "matchLabels");
                final Map<String, String> pods = Trees.texts(peer, "podSelector", "matchLabels");
                if (!namespaces.isEmpty()) {
                    parts.add("namespaces " + Trees.labels(namespaces));
                }
                if (!pods.isEmpty()) {
                    parts.add("pods " + Trees.labels(pods));
                }
                final String block = YamlDocuments.text(peer, "ipBlock", "cidr");
                if (block != null) {
                    parts.add("addresses " + block);
                }
                result.add(parts.isEmpty() ? "all" : String.join(" ", parts));
            }
        }
        return result;
    }

    private static ConceptFact scaling(final Object spec) {
        final String kind = YamlDocuments.text(spec, "scaleTargetRef", "kind");
        final String name = YamlDocuments.text(spec, "scaleTargetRef", "name");
        final String target = kind == null || name == null ? null : kind + "/" + name;
        return new ConceptFact(new ResourceConcept.Scaling(target, Trees.number(spec, "minReplicas"),
            Trees.number(spec, "maxReplicas")), target == null ? List.of() : List.of(target));
    }

    private static String budget(final Object spec) {
        final String min = YamlDocuments.text(spec, "minAvailable");
        return min != null ? "at least " + min + " available"
            : "at most " + Optional.ofNullable(YamlDocuments.text(spec, "maxUnavailable")).orElse("?")
                + " unavailable";
    }

    private static List<String> monitored(final Object spec) {
        final List<String> result = new ArrayList<>();
        for (final Object endpoint : YamlDocuments.list(spec, "endpoints")) {
            result.add(Optional.ofNullable(YamlDocuments.text(endpoint, "path")).orElse("/metrics") + " on "
                + Optional.ofNullable(YamlDocuments.text(endpoint, "port")).orElse("?"));
        }
        for (final Object endpoint : YamlDocuments.list(spec, "podMetricsEndpoints")) {
            result.add(Optional.ofNullable(YamlDocuments.text(endpoint, "path")).orElse("/metrics") + " on "
                + Optional.ofNullable(YamlDocuments.text(endpoint, "port")).orElse("?"));
        }
        return result;
    }

    private static List<String> alerts(final Object spec) {
        final List<String> names = new ArrayList<>();
        for (final Object group : YamlDocuments.list(spec, "groups")) {
            for (final Object rule : YamlDocuments.list(group, "rules")) {
                final String alert = YamlDocuments.text(rule, "alert");
                if (alert != null) {
                    names.add(alert);
                }
            }
        }
        return names.isEmpty() ? List.of() : List.of(names.size() + (names.size() == 1 ? " alert: " : " alerts: ")
            + String.join(", ", names));
    }

    private static ConceptFact described(final ResourceGroup group, final List<String> lines,
            final List<String> references) {
        return new ConceptFact(new ResourceConcept.Described(lines, references, group), references);
    }
}
