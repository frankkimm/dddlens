package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;

/**
 * Writes the overview page for the browser: one image of every diagram, grouped in sections, with a switch between
 * the text forms the images were rendered from.
 */
@FunctionalInterface
public interface ImagesPagePort {

    /**
     * Writes the page.
     *
     * @param fileName file name of the page
     * @param title    title of the page
     * @param subtitle line below the title, e.g. the versions; empty for none
     * @param texts    texts of the page in the language of the output
     * @param entries  the diagrams in the order of the page
     * @return the page
     */
    Document page(String fileName, String title, String subtitle, PageTexts texts, List<PageEntry> entries);
}
