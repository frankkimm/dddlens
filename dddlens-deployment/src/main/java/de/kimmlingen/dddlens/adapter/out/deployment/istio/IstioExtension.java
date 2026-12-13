package de.kimmlingen.dddlens.adapter.out.deployment.istio;

import de.kimmlingen.dddlens.adapter.out.deployment.Icons;
import de.kimmlingen.dddlens.adapter.out.deployment.Trees;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.domain.deployment.DurationText;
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
import java.util.Optional;
import java.util.Set;

/**
 * Interprets the resources of Istio: a virtual service bound to a gateway is an access from outside, one inside the
 * mesh a rule for connections to its host; destination rules add the transport security and subsets; authorization
 * policies say who may call; service entries name hosts outside the mesh.
 */
public final class IstioExtension implements DeploymentExtension {

    /** Kinds this extension interprets and has icons for. */
    public static final List<String> KINDS = List.of("VirtualService", "Gateway", "DestinationRule",
        "AuthorizationPolicy", "ServiceEntry", "PeerAuthentication", "Sidecar");

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn("istio", ExtensionKind.DEPLOYMENT);
    }

    /** {@inheritDoc}. */
    @Override
    public Optional<ConceptFact> interpret(final ResourceDocument document) {
        if (!document.apiGroup().endsWith("istio.io")) {
            return Optional.empty();
        }
        final Object spec = document.at("spec");
        return Optional.ofNullable(switch (document.kind()) {
            case "VirtualService" -> virtualService(spec);
            case "Gateway" -> new ConceptFact(new ResourceConcept.Described(servers(spec), List.of(),
                ResourceGroup.ACCESS), List.of());
            case "DestinationRule" -> destinationRule(spec);
            case "AuthorizationPolicy" -> authorization(spec);
            case "ServiceEntry" -> serviceEntry(spec);
            case "PeerAuthentication" -> new ConceptFact(new ResourceConcept.Described(List.of("mutual TLS "
                + Optional.ofNullable(YamlDocuments.text(spec, "mtls", "mode")).orElse("PERMISSIVE")), List.of(),
                ResourceGroup.NETWORK), List.of());
            case "Sidecar" -> new ConceptFact(new ResourceConcept.Described(List.of("outbound hosts "
                + String.join(", ", hosts(spec))), List.of(), ResourceGroup.NETWORK), List.of());
            default -> null;
        });
    }

    /** {@inheritDoc}. */
    @Override
    public List<IconFact> icons() {
        return Icons.of(KINDS);
    }

    private static ConceptFact virtualService(final Object spec) {
        final List<String> gateways = Trees.strings(spec, "gateways").stream().filter(gateway -> !"mesh"
            .equals(gateway)).toList();
        final List<String> hosts = Trees.strings(spec, "hosts");
        final List<?> http = YamlDocuments.list(spec, "http");
        final Object first = http.isEmpty() ? null : http.getFirst();
        final ResourceConcept.Retries retries = retries(first);
        final String timeout = YamlDocuments.text(first, "timeout");
        final Set<String> references = new LinkedHashSet<>();
        final List<ResourceConcept.AccessRule> rules = new ArrayList<>();
        final List<String> subsets = new ArrayList<>();
        for (final Object route : http) {
            final Object destination = YamlDocuments.at(YamlDocuments.list(route, "route").stream().findFirst()
                .orElse(null), "destination");
            final String host = YamlDocuments.text(destination, "host");
            final String service = host == null ? null : host.split("\\.")[0];
            if (service != null) {
                references.add("Service/" + service);
            }
            final String subset = YamlDocuments.text(destination, "subset");
            if (subset != null && !subsets.contains(subset)) {
                subsets.add(subset);
            }
            final List<?> matches = YamlDocuments.list(route, "match");
            final String rewrite = YamlDocuments.text(route, "rewrite", "uri");
            final String port = YamlDocuments.text(destination, "port", "number");
            if (matches.isEmpty()) {
                rules.add(new ResourceConcept.AccessRule("/", false, service, port, rewrite));
            }
            for (final Object match : matches) {
                final String exact = YamlDocuments.text(match, "uri", "exact");
                final String prefix = Optional.ofNullable(YamlDocuments.text(match, "uri", "prefix"))
                    .orElse(YamlDocuments.text(match, "uri", "regex"));
                rules.add(new ResourceConcept.AccessRule(exact != null ? exact : prefix == null ? "/" : prefix,
                    exact != null, service, port, rewrite));
            }
        }
        if (!gateways.isEmpty()) {
            gateways.forEach(gateway -> references.add("Gateway/" + gateway.substring(gateway.indexOf('/') + 1)));
            return new ConceptFact(new ResourceConcept.Access(ResourceConcept.AccessKind.GATEWAY_ROUTE, hosts, rules,
                gateways.getFirst(), retries, timeout == null ? null : DurationText.parse(timeout)),
                List.copyOf(references));
        }
        return new ConceptFact(new ResourceConcept.ConnectionRule(hosts.isEmpty() ? null : hosts.getFirst(), retries,
            timeout == null ? null : DurationText.parse(timeout), null, subsets), List.copyOf(references));
    }

    private static ResourceConcept.Retries retries(final Object route) {
        final Integer attempts = Trees.number(route, "retries", "attempts");
        return attempts == null ? null : new ResourceConcept.Retries(attempts, YamlDocuments.text(route, "retries",
            "retryOn"));
    }

    private static ConceptFact destinationRule(final Object spec) {
        final List<String> subsets = new ArrayList<>();
        for (final Object subset : YamlDocuments.list(spec, "subsets")) {
            final String name = YamlDocuments.text(subset, "name");
            if (name != null) {
                subsets.add(name);
            }
        }
        final String host = YamlDocuments.text(spec, "host");
        return new ConceptFact(new ResourceConcept.ConnectionRule(host, null, null, YamlDocuments.text(spec,
            "trafficPolicy", "tls", "mode"), subsets), host == null ? List.of()
                : List.of("Service/" + host.split("\\.")[0]));
    }

    private static ConceptFact authorization(final Object spec) {
        final List<String> from = new ArrayList<>();
        final List<String> paths = new ArrayList<>();
        final List<String> methods = new ArrayList<>();
        for (final Object rule : YamlDocuments.list(spec, "rules")) {
            for (final Object source : YamlDocuments.list(rule, "from")) {
                Trees.strings(source, "source", "principals").forEach(principal -> from.add("principal "
                    + principal));
                Trees.strings(source, "source", "namespaces").forEach(namespace -> from.add("namespace "
                    + namespace));
                Trees.strings(source, "source", "requestPrincipals").forEach(principal -> from.add("token "
                    + principal));
            }
            for (final Object target : YamlDocuments.list(rule, "to")) {
                paths.addAll(Trees.strings(target, "operation", "paths"));
                methods.addAll(Trees.strings(target, "operation", "methods"));
            }
        }
        return new ConceptFact(new ResourceConcept.CallPermission(Trees.texts(spec, "selector", "matchLabels"), from,
            paths, methods, Optional.ofNullable(YamlDocuments.text(spec, "action")).orElse("ALLOW")), List.of());
    }

    private static ConceptFact serviceEntry(final Object spec) {
        final List<String> ports = new ArrayList<>();
        for (final Object port : YamlDocuments.list(spec, "ports")) {
            ports.add(YamlDocuments.text(port, "number") + "/" + Optional.ofNullable(YamlDocuments.text(port,
                "protocol")).orElse("TCP"));
        }
        return new ConceptFact(new ResourceConcept.ExternalAccess(Trees.strings(spec, "hosts"), ports,
            YamlDocuments.text(spec, "location")), List.of());
    }

    private static List<String> servers(final Object spec) {
        final List<String> lines = new ArrayList<>();
        for (final Object server : YamlDocuments.list(spec, "servers")) {
            lines.add(YamlDocuments.text(server, "port", "number") + "/" + YamlDocuments.text(server, "port",
                "protocol") + " " + String.join(", ", Trees.strings(server, "hosts")));
        }
        return lines;
    }

    private static List<String> hosts(final Object spec) {
        final List<String> result = new ArrayList<>();
        for (final Object egress : YamlDocuments.list(spec, "egress")) {
            result.addAll(Trees.strings(egress, "hosts"));
        }
        return result;
    }
}
