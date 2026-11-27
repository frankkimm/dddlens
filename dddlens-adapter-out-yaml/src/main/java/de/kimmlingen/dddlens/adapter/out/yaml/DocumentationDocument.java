package de.kimmlingen.dddlens.adapter.out.yaml;

import java.util.List;

/**
 * Documentation pages in a workspace file ({@code documentation}) or a configuration ({@code output.documentation}).
 *
 * @param enabled      whether pages are written
 * @param format       {@code markdown} or {@code asciidoc}
 * @param directory    target folder
 * @param language     {@code en} or {@code de}
 * @param headingLevel level of the top heading, 1 to 4
 * @param sections     sections to write, by their anchors
 * @param indexName    name of the overview page; only in a workspace file
 * @param embed        {@code auto}, {@code svg} or {@code link}
 */
record DocumentationDocument(Boolean enabled, String format, String directory, String language,
        Integer headingLevel, List<String> sections, String indexName, String embed) {
}
