package de.kimmlingen.dddlens.domain.deployment;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Proposes the entry {@code deployments.sources} for a repository from its files: the folders with definitions of
 * deliveries, or else its charts with an environment per file of values next to them.
 */
public final class DeploymentProposal {

    private static final Pattern VALUES = Pattern.compile("values-([A-Za-z0-9._-]+)\\.ya?ml");
    private static final String CHART = "Chart.yaml";
    private static final String DEFAULT_ENVIRONMENT = "default";

    /**
     * Proposes the source of deliveries of a repository.
     *
     * @param repository  address or path of the repository as the workspace file names it
     * @param ref         the state to read; {@code null} for the default branch
     * @param files       the YAML files of the repository, each with its path inside it
     * @param definitions the paths of the files that hold definitions of deliveries, as the extensions read them
     * @return the source; empty if the repository holds neither definitions nor charts
     */
    public Optional<DeploymentSettings.Source> propose(final String repository, final String ref,
            final List<DefinitionFiles.File> files, final Set<String> definitions) {
        final Set<String> definitionFolders = new TreeSet<>();
        for (final DefinitionFiles.File file : files) {
            // templates of a chart are no definitions until rendered
            if (!file.path().matches("(.*/)?templates/.*") && definitions.contains(file.path())) {
                definitionFolders.add(folder(file.path()));
            }
        }
        if (!definitionFolders.isEmpty()) {
            // a definition in the root reads the whole repository
            return Optional.of(new DeploymentSettings.Source(repository, ref, definitionFolders.contains("")
                ? List.of() : List.copyOf(definitionFolders), null));
        }
        final Set<String> chartFolders = new TreeSet<>();
        files.stream().filter(file -> name(file.path()).equals(CHART)).forEach(file -> chartFolders.add(folder(
            file.path())));
        final List<DeploymentSettings.ChartSetting> charts = new ArrayList<>();
        for (final String chart : chartFolders) {
            if (inside(chart, chartFolders)) {
                continue;
            }
            final List<DeploymentSettings.ChartEnvironment> environments = new ArrayList<>();
            files.stream().map(DefinitionFiles.File::path).filter(path -> folder(path).equals(chart)).sorted()
                .forEach(path -> {
                    final Matcher values = VALUES.matcher(name(path));
                    if (values.matches()) {
                        environments.add(new DeploymentSettings.ChartEnvironment(values.group(1), null,
                            List.of(path)));
                    }
                });
            if (environments.isEmpty()) {
                environments.add(new DeploymentSettings.ChartEnvironment(DEFAULT_ENVIRONMENT, null, List.of()));
            }
            charts.add(new DeploymentSettings.ChartSetting(chart.isEmpty() ? "." : chart, environments));
        }
        return charts.isEmpty() ? Optional.empty()
            : Optional.of(new DeploymentSettings.Source(repository, ref, null, charts));
    }

    /** Whether a chart lies inside another one, as a dependency in its folder {@code charts}. */
    private static boolean inside(final String chart, final Set<String> charts) {
        return charts.stream().anyMatch(other -> !other.equals(chart) && (other.isEmpty() || chart.startsWith(other
            + "/")));
    }

    private static String folder(final String path) {
        return path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
    }

    private static String name(final String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
