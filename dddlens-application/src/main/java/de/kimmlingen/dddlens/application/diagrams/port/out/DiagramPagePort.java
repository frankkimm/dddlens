package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;

/**
 * Writes the diagram page: one image of every diagram, grouped in sections, with a table of contents.
 */
public interface DiagramPagePort {

    /**
     * Writes the page.
     *
     * @param fileName file name of the page
     * @param title    title of the page
     * @param subtitle line below the title, e.g. the versions; empty for none
     * @param missing  sentence shown instead of an image that could not be rendered
     * @param entries  the diagrams in the order of the page
     * @return the page
     */
    Document page(String fileName, String title, String subtitle, String missing, List<PageEntry> entries);
}
