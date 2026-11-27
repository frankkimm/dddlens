package de.kimmlingen.dddlens.domain.documentation;

import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Settings of the documentation pages.
 *
 * @param enabled      whether pages are written
 * @param format       their format
 * @param directory    target folder, relative to the workspace file or the output folder, or absolute
 * @param language     language of the fixed texts, {@code en} or {@code de}; {@code null} for that of the output
 * @param headingLevel level of the top heading, 1 to 4
 * @param sections     the sections to write
 * @param indexName    file name of the overview page without extension
 * @param embed        how diagrams are shown
 */
public record DocumentationSettings(boolean enabled, DocumentationFormat format, Path directory, String language,
        int headingLevel, Set<SectionId> sections, String indexName, EmbedMode embed) {

    /** Default target folder. */
    public static final Path DEFAULT_DIRECTORY = Path.of("docs-generated");

    /** Default name of the overview page. */
    public static final String DEFAULT_INDEX = "index";

    /**
     * Validates the components and applies the defaults.
     *
     * @param enabled      on or off
     * @param format       format or {@code null} for Markdown
     * @param directory    folder or {@code null} for {@link #DEFAULT_DIRECTORY}
     * @param language     {@code en}, {@code de} or {@code null}
     * @param headingLevel 1 to 4; 0 for 1
     * @param sections     sections or {@code null} for all
     * @param indexName    name or {@code null} for {@link #DEFAULT_INDEX}
     * @param embed        mode or {@code null} for {@link EmbedMode#AUTO}
     */
    public DocumentationSettings {
        format = format == null ? DocumentationFormat.MARKDOWN : format;
        directory = directory == null ? DEFAULT_DIRECTORY : directory;
        if (language != null && !language.equals("en") && !language.equals("de")) {
            throw new IllegalArgumentException("Unknown language of the documentation: " + language);
        }
        headingLevel = headingLevel == 0 ? 1 : headingLevel;
        if (headingLevel < 1 || headingLevel > 4) {
            throw new IllegalArgumentException("The heading level is 1 to 4, not " + headingLevel);
        }
        sections = sections == null || sections.isEmpty() ? Collections.unmodifiableSet(EnumSet.allOf(SectionId.class))
            : Collections.unmodifiableSet(EnumSet.copyOf(sections));
        indexName = indexName == null || indexName.isBlank() ? DEFAULT_INDEX : indexName;
        embed = embed == null ? EmbedMode.AUTO : embed;
    }

    /**
     * Returns the settings without pages, the default.
     *
     * @return the settings
     */
    public static DocumentationSettings off() {
        return new DocumentationSettings(false, null, null, null, 0, null, null, null);
    }

    /**
     * Returns the settings with pages and otherwise the defaults, as the analysis proposes them.
     *
     * @return the settings
     */
    public static DocumentationSettings on() {
        return new DocumentationSettings(true, null, null, null, 0, null, null, null);
    }

    /**
     * Returns the language of the pages.
     *
     * @param outputLanguage language of the other outputs
     * @return the language
     */
    public String languageOr(final String outputLanguage) {
        return language != null ? language : Objects.requireNonNullElse(outputLanguage, "en");
    }

    /**
     * Returns these settings with the target folder resolved against a folder, unless it is absolute.
     *
     * @param base the folder, e.g. that of the workspace file
     * @return the settings
     */
    public DocumentationSettings resolvedAgainst(final Path base) {
        return new DocumentationSettings(enabled, format, base.resolve(directory).normalize(), language, headingLevel,
            sections, indexName, embed);
    }

    /**
     * Checks whether a section is written.
     *
     * @param section the section
     * @return {@code true} if selected
     */
    public boolean shows(final SectionId section) {
        return sections.contains(section);
    }
}
