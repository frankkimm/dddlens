package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Groups the models of an application into processes with their versions: models with the same identifier of a
 * process, and without it models of the same normalised name, describe one process. A model belongs to the
 * application that deploys it; models of further sources are never deployed. The deployed version leads.
 */
public final class ProcessVersions {

    private ProcessVersions() {
    }

    /**
     * Groups the models.
     *
     * @param application name of the application
     * @param models      its models
     * @param deployments its deployments
     * @param findings    collects the hints on processes nobody deploys and on incomplete models
     * @return the processes, sorted by key
     */
    public static List<ProcessEntry> group(final String application, final List<ProcessModel> models,
            final List<ProcessDeployment> deployments, final List<Finding> findings) {
        final Map<String, List<ProcessVersion>> byKey = new LinkedHashMap<>();
        final boolean onlyUnnamed = !deployments.isEmpty() && deployments.stream()
            .allMatch(ProcessDeployment::unnamed);
        final List<ProcessModel> ordered = models.stream().sorted(Comparator.comparing((ProcessModel model) ->
            model.origin().further()).thenComparing(ProcessModel::path)).toList();
        for (final ProcessModel model : ordered) {
            model.notes().forEach(note -> findings.add(Finding.of(FindingCategory.PROCESS_MODEL_INCOMPLETE, null,
                model.path(), note)));
            // deployments whose names are known only at run time deploy the own models, unless others name them
            final boolean deployed = !model.origin().further() && (deployments.stream()
                .anyMatch(deployment -> deployment.covers(model)) || onlyUnnamed);
            for (final Process process : model.processes()) {
                byKey.computeIfAbsent(process.id(), key -> new ArrayList<>())
                    .add(new ProcessVersion(model, process, deployed));
            }
        }
        mergeByName(byKey);
        final List<ProcessEntry> entries = new ArrayList<>();
        for (final Map.Entry<String, List<ProcessVersion>> group : byKey.entrySet()) {
            final List<ProcessVersion> versions = new ArrayList<>(group.getValue());
            versions.sort(Comparator.comparing((ProcessVersion version) -> !version.deployed())
                .thenComparing(version -> version.model().origin().further())
                .thenComparing(version -> version.model().path()));
            final ProcessVersion leading = versions.removeFirst();
            final List<String> deployedBy = leading.deployed() ? List.of(application) : List.of();
            entries.add(new ProcessEntry(group.getKey(), leading, versions, differences(leading, versions),
                deployedBy));
            if (!leading.deployed() && leading.process().executable()) {
                findings.add(Finding.of(FindingCategory.PROCESS_NOT_DEPLOYED, null, leading.process().label(),
                    leading.label()));
            }
        }
        entries.sort(Comparator.comparing(ProcessEntry::key));
        return List.copyOf(entries);
    }

    /** Puts groups whose processes carry the same normalised name into the first of them. */
    private static void mergeByName(final Map<String, List<ProcessVersion>> byKey) {
        final Map<String, String> firstKeyOfName = new LinkedHashMap<>();
        for (final String key : List.copyOf(byKey.keySet())) {
            final Set<String> names = new LinkedHashSet<>();
            byKey.get(key).forEach(version -> names.add(normalized(version.process().label())));
            String target = null;
            for (final String name : names) {
                target = firstKeyOfName.get(name);
                if (target != null) {
                    break;
                }
            }
            if (target == null) {
                names.forEach(name -> firstKeyOfName.putIfAbsent(name, key));
            } else {
                byKey.get(target).addAll(byKey.remove(key));
            }
        }
    }

    /**
     * Normalises a name for comparison: lower case, without spaces and special characters.
     *
     * @param name the name
     * @return the normalised name
     */
    public static String normalized(final String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** The steps only in some versions, as {@code id (work type) – version}. */
    private static List<String> differences(final ProcessVersion leading, final List<ProcessVersion> others) {
        final List<String> result = new ArrayList<>();
        final Set<String> leadingSteps = steps(leading.process());
        for (final ProcessVersion other : others) {
            final Set<String> otherSteps = steps(other.process());
            for (final String step : otherSteps) {
                if (!leadingSteps.contains(step)) {
                    result.add(step + " – " + other.label());
                }
            }
            for (final String step : leadingSteps) {
                if (!otherSteps.contains(step)) {
                    result.add(step + " – " + leading.label());
                }
            }
        }
        return result.stream().distinct().toList();
    }

    private static Set<String> steps(final Process process) {
        final Set<String> result = new LinkedHashSet<>();
        for (final ProcessElement step : process.steps()) {
            result.add(step.work().workType() == null ? step.id() : step.id() + " (" + step.work().workType() + ")");
        }
        return result;
    }
}
