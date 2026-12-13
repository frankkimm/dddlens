package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.domain.documentation.EmbedMode;
import java.util.Map;
import java.util.Objects;

/**
 * What a format needs besides the page: language, heading level, how diagrams are shown and where the files are.
 *
 * @param language     language of the fixed texts, {@code en} or {@code de}
 * @param headingLevel level of the top heading, 1 to 4
 * @param embed        how diagrams are shown
 * @param diagrams     files of the diagrams by their identifier, e.g. {@code domain/aggregate-Order}
 * @param pageLinks    relative paths of other pages by their identifier, e.g. {@code billing → billing.md}
 * @param sources      where links into the sources lead
 */
public record PageContext(String language, int headingLevel, EmbedMode embed, Map<String, DiagramFiles> diagrams,
        Map<String, String> pageLinks, PageSources sources) {

    /**
     * Validates the components and copies the maps.
     *
     * @param language     language; {@code null} becomes {@code en}
     * @param headingLevel level; 0 becomes 1
     * @param embed        mode; {@code null} becomes {@link EmbedMode#AUTO}
     * @param diagrams     files or {@code null}
     * @param pageLinks    links or {@code null}
     * @param sources      sources; {@code null} becomes {@link PageSources#NONE}
     */
    public PageContext {
        sources = Objects.requireNonNullElse(sources, PageSources.NONE);
        language = Objects.requireNonNullElse(language, "en");
        headingLevel = headingLevel == 0 ? 1 : headingLevel;
        embed = Objects.requireNonNullElse(embed, EmbedMode.AUTO);
        diagrams = diagrams == null ? Map.of() : Map.copyOf(diagrams);
        pageLinks = pageLinks == null ? Map.of() : Map.copyOf(pageLinks);
    }

    /**
     * Creates the context without links into the sources.
     *
     * @param language     language; {@code null} becomes {@code en}
     * @param headingLevel level; 0 becomes 1
     * @param embed        mode; {@code null} becomes {@link EmbedMode#AUTO}
     * @param diagrams     files or {@code null}
     * @param pageLinks    links or {@code null}
     */
    public PageContext(final String language, final int headingLevel, final EmbedMode embed,
            final Map<String, DiagramFiles> diagrams, final Map<String, String> pageLinks) {
        this(language, headingLevel, embed, diagrams, pageLinks, null);
    }
}
