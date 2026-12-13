package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.deployment.DurationText;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentNaming;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Reads the deliveries, the files of the catalogue and the hints of the applications of a workspace file.
 */
final class DeploymentSettingsReader {

    private final ObjectMapper mapper;
    private final String fileName;
    private final String text;
    private final Path directory;

    /**
     * Creates the reader.
     *
     * @param mapper    the mapper of the file, for positions
     * @param fileName  name of the file for messages
     * @param text      text of the file, for positions
     * @param directory folder of the file, against which relative paths are resolved
     */
    DeploymentSettingsReader(final ObjectMapper mapper, final String fileName, final String text,
            final Path directory) {
        this.mapper = mapper;
        this.fileName = fileName;
        this.text = text;
        this.directory = directory;
    }

    /**
     * Reads the settings.
     *
     * @param doc      the deliveries; {@code null} if none
     * @param catalogs further files of the catalogue; {@code null} if none
     * @param hints    per application its hints, {@code null} values for none
     * @return the settings
     */
    DeploymentSettings read(final DeploymentsDocument doc, final List<String> catalogs,
            final Map<String, DeploymentsDocument.HintsDocument> hints) {
        final Map<String, DeploymentSettings.Hints> perApplication = new LinkedHashMap<>();
        hints.forEach((application, hint) -> {
            if (hint != null) {
                perApplication.put(application, new DeploymentSettings.Hints(hint.images(), hint.charts()));
            }
        });
        if (doc == null) {
            return new DeploymentSettings(null, null, null, null, null, catalogs, perApplication);
        }
        final List<DeploymentSettings.Source> sources = new ArrayList<>();
        // a source given as a relative path keeps its spelling, so that pages and system.json show no local folder;
        // a mapping of that spelling leads to the folder
        final List<DeploymentSettings.RepositoryMapping> folders = new ArrayList<>();
        for (int index = 0; index < doc.sources().size(); index++) {
            final DeploymentsDocument.SourceDocument source = doc.sources().get(index);
            final String key = "sources";
            if (source.repository().isBlank()) {
                throw invalid(key, "a source needs a repository");
            }
            final String folder = local(source.repository());
            if (!folder.equals(source.repository())) {
                folders.add(new DeploymentSettings.RepositoryMapping(source.repository(), folder));
            }
            sources.add(new DeploymentSettings.Source(source.repository(), source.ref(), source.paths(),
                source.charts() == null ? null : source.charts().stream().map(chart ->
                    new DeploymentSettings.ChartSetting(chart.path(), chart.environments() == null ? null
                        : chart.environments().stream().map(environment -> new DeploymentSettings.ChartEnvironment(
                            environment.name(), environment.namespace(), environment.values())).toList())).toList()));
        }
        final List<DeploymentSettings.RepositoryMapping> mappings = new ArrayList<>();
        if (doc.repositories() != null) {
            doc.repositories().forEach(mapping -> mappings.add(new DeploymentSettings.RepositoryMapping(
                mapping.from(), local(mapping.to()))));
        }
        mappings.addAll(folders);
        return new DeploymentSettings(sources, mappings, naming(doc.environments()), timeout(doc.timeout()),
            doc.helm() == null || doc.helm().isBlank() ? null : directory.resolve(doc.helm()).normalize(), catalogs,
            perApplication, doc.buildDependencies() == null || doc.buildDependencies());
    }

    private EnvironmentNaming naming(final DeploymentsDocument.EnvironmentsDocument doc) {
        if (doc == null) {
            return null;
        }
        final EnvironmentNaming.Basis basis;
        final String from = doc.from() == null ? "namespace" : doc.from().toLowerCase(Locale.ROOT);
        switch (from) {
            case "namespace" -> basis = EnvironmentNaming.Basis.NAMESPACE;
            case "application" -> basis = EnvironmentNaming.Basis.DEFINITION;
            default -> throw invalid("environments", "unknown value '" + doc.from()
                + "' of from; known: namespace, application");
        }
        if (doc.pattern() == null || doc.pattern().isBlank()) {
            return new EnvironmentNaming(null, basis);
        }
        try {
            return new EnvironmentNaming(Pattern.compile(doc.pattern()), basis);
        } catch (final PatternSyntaxException e) {
            throw invalid("environments", "the pattern is no regular expression: " + e.getDescription());
        }
    }

    private Duration timeout(final String value) {
        if (value == null) {
            return null;
        }
        final Duration duration = DurationText.parse(value);
        if (duration == null || duration.isZero()) {
            throw invalid("timeout", "'" + value + "' is no duration such as 60s or 2m");
        }
        return duration;
    }

    /** Resolves paths against the folder of the workspace with {@code /}; addresses with a scheme stay untouched. */
    private String local(final String value) {
        if (value.contains("://") || value.startsWith("git@") || Path.of(value).isAbsolute()
            || value.matches("^[A-Za-z]:[\\\\/].*")) {
            return value;
        }
        final String resolved = directory.resolve(value).normalize().toString().replace('\\', '/');
        return value.endsWith("/") && !resolved.endsWith("/") ? resolved + "/" : resolved;
    }

    private DddlensException invalid(final String key, final String reason) {
        final String position = YamlLocations.valuePosition(mapper, text, "deployments", key);
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, fileName
            + (position.isEmpty() ? "" : " at " + position) + " (deployments." + key + "): " + reason);
    }
}
