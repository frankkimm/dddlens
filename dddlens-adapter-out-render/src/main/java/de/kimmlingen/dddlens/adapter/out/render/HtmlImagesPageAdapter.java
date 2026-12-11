package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImagesPagePort;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;

/**
 * Writes the overview page for the browser as HTML: one image of every diagram with a switch between the text forms,
 * links to the texts and to the pages drawing the diagrams in the browser.
 */
public class HtmlImagesPageAdapter implements ImagesPagePort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document page(final String fileName, final String title, final String subtitle, final PageTexts texts,
            final List<PageEntry> entries) {
        return new Document(fileName, HtmlPages.images(title, subtitle, texts, entries));
    }
}
