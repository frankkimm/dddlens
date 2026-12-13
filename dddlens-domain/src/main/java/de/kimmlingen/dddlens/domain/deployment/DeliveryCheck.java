package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Checks deliveries: what their definitions refer to, files of values no definition uses, charts delivered twice into
 * one namespace, and, once rendered, workloads and services.
 */
public final class DeliveryCheck {

    private static final Pattern VALUES_FILE = Pattern.compile("(?i)values[^/]*\\.ya?ml");

    /**
     * A finding for a reference of a definition that leads nowhere.
     *
     * @param definition the definition
     * @param what       what is missing, e.g. {@code the branch dev of https://…}
     * @param why        the message of the source, may be empty
     * @return the finding
     */
    public SystemFinding missing(final DeliveryDefinition definition, final String what, final String why) {
        return SystemFinding.of(SystemFinding.Category.DEPLOYMENT_REFERENCE_MISSING, "", definition.name() + " ("
            + definition.origin().place() + ")", "The definition " + definition.name() + " refers to " + what
            + ", which does not exist" + (why == null || why.isBlank() ? "" : ": " + why));
    }

    /**
     * Charts delivered twice into the same namespace of one environment by different definitions; the same namespace
     * in two environments lies in different places.
     *
     * @param deliveries the deliveries before rendering
     * @return the findings, one per chart and namespace
     */
    public List<SystemFinding> duplicates(final Collection<Delivery> deliveries) {
        final Map<String, Set<String>> definitions = new LinkedHashMap<>();
        for (final Delivery delivery : deliveries) {
            definitions.computeIfAbsent(delivery.chart().reachedAs() + "|" + delivery.chart().path() + "|"
                + delivery.namespace() + "|" + delivery.environment(), key -> new TreeSet<>())
                .add(delivery.definition());
        }
        final List<SystemFinding> findings = new ArrayList<>();
        definitions.forEach((key, names) -> {
            if (names.size() > 1) {
                final String[] parts = key.split("\\|", -1);
                findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_DUPLICATED, "", parts[1] + " in "
                    + parts[2], "The chart " + parts[1] + " is delivered into the namespace " + parts[2] + " by "
                        + String.join(" and ", names)));
            }
        });
        return findings;
    }

    /**
     * Files of values that lie next to delivered ones but are used by no definition.
     *
     * @param neighbours per folder of a delivered file of values the files in it, as {@code repository|path}
     * @param used       the delivered files, as {@code repository|path}
     * @return the findings
     */
    public List<SystemFinding> notDelivered(final Collection<String> neighbours, final Set<String> used) {
        final List<SystemFinding> findings = new ArrayList<>();
        for (final String file : new TreeSet<>(neighbours)) {
            final String path = file.substring(file.indexOf('|') + 1);
            if (!used.contains(file) && VALUES_FILE.matcher(path.substring(path.lastIndexOf('/') + 1)).matches()) {
                findings.add(SystemFinding.of(SystemFinding.Category.VALUES_NOT_DELIVERED, "", path,
                    "The file of values " + path + " is used by no definition"));
            }
        }
        return findings;
    }

    /**
     * Checks the rendered resources of a delivery: limits, probes and fixed images of workloads, and services that
     * select no workload.
     *
     * @param delivery the delivery
     * @return the findings
     */
    public List<SystemFinding> rendered(final Delivery delivery) {
        final List<SystemFinding> findings = new ArrayList<>();
        final List<ResourceConcept.Workload> workloads = new ArrayList<>();
        for (final Resource resource : delivery.resources()) {
            if (resource.concept() instanceof ResourceConcept.Workload workload) {
                workloads.add(workload);
                final String participant = resource.application() == null ? "" : resource.application();
                final String subject = subject(delivery, resource);
                if (workload.limits().isEmpty()) {
                    findings.add(SystemFinding.of(SystemFinding.Category.WORKLOAD_WITHOUT_LIMITS, participant,
                        subject, "The workload " + resource.key() + " sets no resource limits"));
                }
                if (workload.probes().isEmpty() && !workload.job()) {
                    findings.add(SystemFinding.of(SystemFinding.Category.WORKLOAD_WITHOUT_PROBES, participant,
                        subject, "The workload " + resource.key() + " has no probes"));
                }
                if (workload.image() != null && !workload.image().fixed()) {
                    findings.add(SystemFinding.of(SystemFinding.Category.IMAGE_WITHOUT_FIXED_STATE, participant,
                        subject, "The image " + workload.image().nameWithState() + " of " + resource.key()
                            + " names no fixed state"));
                }
            }
        }
        for (final Resource resource : delivery.resources()) {
            if (resource.concept() instanceof ResourceConcept.ServiceEndpoint service && !service.selector().isEmpty()
                && workloads.stream().noneMatch(workload -> workload.selectorLabels().entrySet()
                    .containsAll(service.selector().entrySet()))) {
                findings.add(SystemFinding.of(SystemFinding.Category.SERVICE_WITHOUT_WORKLOAD,
                    resource.application() == null ? "" : resource.application(), subject(delivery, resource),
                    "The service " + resource.name() + " selects no workload of its delivery"));
            }
        }
        return findings;
    }

    /**
     * The subject of a finding at a resource: environment, definition and resource.
     *
     * @param delivery the delivery
     * @param resource the resource
     * @return e.g. {@code test order-test Deployment/order}
     */
    public static String subject(final Delivery delivery, final Resource resource) {
        return delivery.environment() + " " + delivery.definition() + " " + resource.key();
    }
}
