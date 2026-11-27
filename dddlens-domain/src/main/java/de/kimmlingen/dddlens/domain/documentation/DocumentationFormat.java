package de.kimmlingen.dddlens.domain.documentation;

/**
 * Format of the documentation pages.
 */
public enum DocumentationFormat {

    /** GitHub Markdown, file extension {@code md}. */
    MARKDOWN("md"),
    /** AsciiDoc, file extension {@code adoc}. */
    ASCIIDOC("adoc"),
    /** A standalone HTML page to read in the browser, file extension {@code html}. */
    HTML("html");

    private final String extension;

    DocumentationFormat(final String extension) {
        this.extension = extension;
    }

    /**
     * Returns the file extension.
     *
     * @return the extension without dot
     */
    public String extension() {
        return extension;
    }
}
