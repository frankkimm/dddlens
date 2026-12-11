package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fixed texts of the overview page for the browser.
 *
 * @param language    language of the page, e.g. {@code de}
 * @param missing     sentence shown instead of an image that could not be rendered
 * @param rendering   caption of the switch between the text forms
 * @param interactive text of the link to the page that draws a diagram in the browser
 * @param links       links shown below the title, text to relative path, in order
 */
public record PageTexts(String language, String missing, String rendering, String interactive,
        Map<String, String> links) {

    /**
     * Copies the links.
     *
     * @param language    language
     * @param missing     sentence for a missing image
     * @param rendering   caption of the switch
     * @param interactive text of the link to the drawing page
     * @param links       links; {@code null} becomes none
     */
    public PageTexts {
        links = links == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(links));
    }
}
