package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.Page;
import de.kimmlingen.dddlens.domain.output.Document;

/**
 * Writes a page in one format.
 */
public interface DocumentationPagePort {

    /**
     * Returns the format of this port.
     *
     * @return the format
     */
    DocumentationFormat format();

    /**
     * Renders a page.
     *
     * @param page    the page
     * @param context language, heading level, diagrams and links
     * @return the file, named after the page with the extension of the format
     */
    Document render(Page page, PageContext context);
}
