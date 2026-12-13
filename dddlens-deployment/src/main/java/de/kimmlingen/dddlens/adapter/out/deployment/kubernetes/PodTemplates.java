package de.kimmlingen.dddlens.adapter.out.deployment.kubernetes;

import de.kimmlingen.dddlens.adapter.out.deployment.Trees;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads a workload from the template of its pods: the first container is the one that matters.
 */
public final class PodTemplates {

    private static final List<String> PROBES = List.of("liveness", "readiness", "startup");

    private PodTemplates() {
    }

    /**
     * Reads a workload.
     *
     * @param pod      the specification of the pods
     * @param replicas wanted replicas; {@code null} if not fixed
     * @param selector labels that select the pods
     * @param job      whether it runs to its end
     * @return the workload with its references to configurations, secrets and claims
     */
    public static ConceptFact workload(final Object pod, final Integer replicas, final Map<String, String> selector,
            final boolean job) {
        final List<?> containers = YamlDocuments.list(pod, "containers");
        final Object container = containers.isEmpty() ? Map.of() : containers.getFirst();
        final Set<String> references = new LinkedHashSet<>();
        final List<String> mounted = new ArrayList<>();
        final List<ResourceConcept.EnvironmentEntry> environment = new ArrayList<>();
        for (final Object entry : YamlDocuments.list(container, "env")) {
            final ResourceConcept.KeyRef secret = key(entry, "secretKeyRef");
            final ResourceConcept.KeyRef config = key(entry, "configMapKeyRef");
            if (secret != null) {
                references.add("Secret/" + secret.name());
            }
            if (config != null) {
                references.add("ConfigMap/" + config.name());
            }
            final String name = YamlDocuments.text(entry, "name");
            if (name != null) {
                environment.add(new ResourceConcept.EnvironmentEntry(name, YamlDocuments.text(entry, "value"),
                    secret, config));
            }
        }
        for (final Object from : YamlDocuments.list(container, "envFrom")) {
            add(from, "configMapRef", "ConfigMap", mounted, references);
            add(from, "secretRef", "Secret", mounted, references);
        }
        for (final Object volume : YamlDocuments.list(pod, "volumes")) {
            final String config = YamlDocuments.text(volume, "configMap", "name");
            final String secret = YamlDocuments.text(volume, "secret", "secretName");
            final String claim = YamlDocuments.text(volume, "persistentVolumeClaim", "claimName");
            if (config != null) {
                mounted.add("ConfigMap/" + config);
                references.add("ConfigMap/" + config);
            }
            if (secret != null) {
                mounted.add("Secret/" + secret);
                references.add("Secret/" + secret);
            }
            if (claim != null) {
                references.add("PersistentVolumeClaim/" + claim);
            }
        }
        final List<ResourceConcept.Probe> probes = new ArrayList<>();
        for (final String kind : PROBES) {
            final Object probe = YamlDocuments.at(container, kind + "Probe");
            if (probe instanceof Map<?, ?>) {
                final String port = YamlDocuments.text(probe, "httpGet", "port") != null
                    ? YamlDocuments.text(probe, "httpGet", "port") : YamlDocuments.text(probe, "tcpSocket", "port");
                probes.add(new ResourceConcept.Probe(kind, YamlDocuments.text(probe, "httpGet", "path"), port));
            }
        }
        final String image = YamlDocuments.text(container, "image");
        final String account = YamlDocuments.text(pod, "serviceAccountName");
        if (account != null) {
            references.add("ServiceAccount/" + account);
        }
        return new ConceptFact(new ResourceConcept.Workload(image == null ? null : ImageRef.parse(image), replicas,
            Trees.texts(container, "resources", "limits"), Trees.texts(container, "resources", "requests"), probes,
            environment, mounted, selector, job), List.copyOf(references));
    }

    private static ResourceConcept.KeyRef key(final Object entry, final String kind) {
        final Object reference = YamlDocuments.at(entry, "valueFrom", kind);
        final String name = YamlDocuments.text(reference, "name");
        return name == null ? null : new ResourceConcept.KeyRef(name, YamlDocuments.text(reference, "key"));
    }

    private static void add(final Object from, final String key, final String kind, final List<String> mounted,
            final Set<String> references) {
        final String name = YamlDocuments.text(from, key, "name");
        if (name != null) {
            mounted.add(kind + "/" + name);
            references.add(kind + "/" + name);
        }
    }
}
