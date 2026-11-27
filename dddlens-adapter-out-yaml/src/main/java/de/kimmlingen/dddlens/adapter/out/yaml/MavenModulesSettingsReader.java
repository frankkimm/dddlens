package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the section {@code mavenModules} of {@code dddlens.yaml}; unknown values are configuration errors naming line
 * and column.
 */
final class MavenModulesSettingsReader {

    private final ObjectMapper mapper;

    private final String file;

    private final String text;

    /**
     * Creates the reader.
     *
     * @param mapper the YAML mapper
     * @param file   name of the file, for messages
     * @param text   content of the file, for positions
     */
    MavenModulesSettingsReader(final ObjectMapper mapper, final String file, final String text) {
        this.mapper = mapper;
        this.file = file;
        this.text = text;
    }

    /**
     * Turns the section into settings.
     *
     * @param doc the section; {@code null} for the defaults
     * @return the settings
     */
    ModuleSettings read(final ConfigurationDocument.MavenModulesDocument doc) {
        if (doc == null) {
            return ModuleSettings.defaults();
        }
        final Severity severity = doc.severity() == null ? null : Arrays.stream(Severity.values())
            .filter(value -> value.name().equalsIgnoreCase(doc.severity())).findFirst()
            .orElseThrow(() -> invalid(doc.severity(), "severity", List.of("info", "warning", "error"),
                "mavenModules", "severity"));
        final Map<String, ModuleLayer> layers = new LinkedHashMap<>();
        if (doc.layers() != null) {
            doc.layers().forEach((module, layer) -> layers.put(module, ModuleLayer.ofFileName(layer)
                .filter(ModuleLayer::checked)
                .orElseThrow(() -> invalid(layer, "layer", List.of("domain", "application", "inbound", "outbound",
                    "configuration"), "mavenModules", "layers", module))));
        }
        final Map<String, LibraryGroup> groups = new LinkedHashMap<>();
        if (doc.libraryGroups() != null) {
            doc.libraryGroups().forEach((prefix, group) -> groups.put(prefix, LibraryGroup.ofFileName(
                group == null ? "" : group.toLowerCase(Locale.ROOT)).orElseThrow(() -> invalid(group, "library group",
                    Arrays.stream(LibraryGroup.values()).map(LibraryGroup::fileName).toList(), "mavenModules",
                    "libraryGroups", prefix))));
        }
        return new ModuleSettings(doc.diagram() == null || doc.diagram(), doc.check() == null || doc.check(),
            severity, layers, groups, doc.domainAllowed());
    }

    private DddlensException invalid(final String value, final String what, final List<String> known,
            final String... path) {
        final String position = YamlLocations.valuePosition(mapper, text, path);
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, file
            + (position.isEmpty() ? "" : " at " + position) + " (" + String.join(".", path) + "): unknown " + what
            + " '" + value + "'; known: " + known);
    }
}
