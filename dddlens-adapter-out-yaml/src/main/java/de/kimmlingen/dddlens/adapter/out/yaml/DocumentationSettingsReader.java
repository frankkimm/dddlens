package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.EmbedMode;
import de.kimmlingen.dddlens.domain.documentation.SectionId;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads the settings of the documentation pages. Every error names the file, the position and the allowed values.
 */
final class DocumentationSettingsReader {

    /** Sections of an architecture page and of the overview page, by their anchors. */
    static final List<String> SECTIONS = Arrays.stream(SectionId.values())
        .filter(id -> id != SectionId.SYSTEM_FINDINGS && id != SectionId.SYSTEM_DEPLOYMENT)
        .map(SectionId::anchor).toList();

    private final ObjectMapper mapper;
    private final String fileName;
    private final String text;
    private final List<String> path;
    private final boolean workspace;

    /**
     * Creates the reader.
     *
     * @param mapper    the YAML mapper, for positions
     * @param fileName  name of the file in messages
     * @param text      content of the file
     * @param workspace {@code true} for a workspace file ({@code documentation}), {@code false} for a configuration
     *                  ({@code output.documentation})
     */
    DocumentationSettingsReader(final ObjectMapper mapper, final String fileName, final String text,
            final boolean workspace) {
        this.mapper = mapper;
        this.fileName = fileName;
        this.text = text;
        this.workspace = workspace;
        this.path = workspace ? List.of("documentation") : List.of("output", "documentation");
    }

    /**
     * Reads the settings.
     *
     * @param doc the section; {@code null} for the default (no pages)
     * @return the settings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} for an invalid value
     */
    DocumentationSettings read(final DocumentationDocument doc) {
        if (doc == null) {
            return DocumentationSettings.off();
        }
        if (!workspace && doc.indexName() != null) {
            throw invalid("indexName", "only a workspace file has an overview page");
        }
        // the pages for a documentation are Markdown or AsciiDoc; HTML comes with the output format html
        final DocumentationFormat format = doc.format() == null ? null : pageFormat(doc.format());
        final EmbedMode embed = doc.embed() == null ? null : parse("embed", doc.embed(), EmbedMode.class);
        if (doc.language() != null && !List.of("en", "de").contains(doc.language())) {
            throw invalid("language", "unknown language '" + doc.language() + "'; known: en, de");
        }
        final int level = doc.headingLevel() == null ? 1 : doc.headingLevel();
        if (level < 1 || level > 4) {
            throw invalid("headingLevel", "the level is 1 to 4, not " + level);
        }
        final Set<SectionId> sections = EnumSet.noneOf(SectionId.class);
        if (doc.sections() != null) {
            for (final String anchor : doc.sections()) {
                sections.add(SectionId.ofAnchor(anchor).orElseThrow(() -> invalid("sections",
                    "unknown section '" + anchor + "'; known: " + String.join(", ", SECTIONS))));
            }
            if (sections.contains(SectionId.FINDINGS)) {
                sections.add(SectionId.SYSTEM_FINDINGS);
            }
            if (sections.contains(SectionId.DEPLOYMENT)) {
                sections.add(SectionId.SYSTEM_DEPLOYMENT);
            }
        }
        return new DocumentationSettings(doc.enabled() != null && doc.enabled(), format,
            doc.directory() == null ? null : Path.of(doc.directory()), doc.language(), level,
            sections.isEmpty() ? null : sections, doc.indexName(), embed);
    }

    private <E extends Enum<E>> E parse(final String key, final String value, final Class<E> type) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            throw invalid(key, "unknown value '" + value + "'; known: " + Arrays.stream(type.getEnumConstants())
                .map(constant -> constant.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
        }
    }

    private DocumentationFormat pageFormat(final String value) {
        if ("markdown".equalsIgnoreCase(value)) {
            return DocumentationFormat.MARKDOWN;
        }
        if ("asciidoc".equalsIgnoreCase(value)) {
            return DocumentationFormat.ASCIIDOC;
        }
        throw invalid("format", "unknown value '" + value + "'; known: markdown, asciidoc");
    }

    private DddlensException invalid(final String key, final String reason) {
        final List<String> keys = new ArrayList<>(path);
        keys.add(key);
        final String position = YamlLocations.valuePosition(mapper, text, keys.toArray(String[]::new));
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, fileName
            + (position.isEmpty() ? "" : " at " + position) + " (" + String.join(".", keys) + "): " + reason);
    }
}
