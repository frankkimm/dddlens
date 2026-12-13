package de.kimmlingen.dddlens.adapter.out.deployment.openshift;

import de.kimmlingen.dddlens.adapter.out.deployment.Icons;
import de.kimmlingen.dddlens.adapter.out.deployment.Trees;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.adapter.out.deployment.kubernetes.PodTemplates;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import de.kimmlingen.dddlens.spi.deployment.ResourceDocument;
import java.util.List;
import java.util.Optional;

/**
 * Interprets routes of OpenShift as accesses from outside and its deployment configurations as workloads.
 */
public final class OpenShiftExtension implements DeploymentExtension {

    /** Kinds this extension interprets and has icons for. */
    public static final List<String> KINDS = List.of("Route", "DeploymentConfig");

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn("openshift", ExtensionKind.DEPLOYMENT);
    }

    /** {@inheritDoc}. */
    @Override
    public Optional<ConceptFact> interpret(final ResourceDocument document) {
        final Object spec = document.at("spec");
        if ("Route".equals(document.kind()) && document.apiGroup().endsWith("openshift.io")) {
            final String service = YamlDocuments.text(spec, "to", "name");
            final String host = YamlDocuments.text(spec, "host");
            return Optional.of(new ConceptFact(new ResourceConcept.Access(ResourceConcept.AccessKind.ROUTE,
                host == null ? List.of() : List.of(host), List.of(new ResourceConcept.AccessRule(Optional.ofNullable(
                    YamlDocuments.text(spec, "path")).orElse("/"), false, service, YamlDocuments.text(spec, "port",
                        "targetPort"), null)), null, null, null), service == null ? List.of()
                            : List.of("Service/" + service)));
        }
        if ("DeploymentConfig".equals(document.kind())) {
            return Optional.of(PodTemplates.workload(YamlDocuments.at(spec, "template", "spec"), Optional
                .ofNullable(Trees.number(spec, "replicas")).orElse(1), Trees.texts(spec, "selector"), false));
        }
        return Optional.empty();
    }

    /** {@inheritDoc}. */
    @Override
    public List<IconFact> icons() {
        return Icons.of(KINDS);
    }
}
