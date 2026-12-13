package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;

/**
 * The formats of the output of diagrams: the texts for nomnoml and PlantUML, pages for the browser and the images.
 */
public final class OutputFormats {

    /** Images of the diagrams, rendered by dddlens itself. */
    public static final String SVG = "svg";

    /**
     * The formats of an output that names none: both text forms, pages for the browser and images, so that the first
     * run already shows pictures. Whoever wants no images names the formats without {@value #SVG}.
     */
    public static final List<String> DEFAULT = List.of("nomnoml", "plantuml", "html", SVG);

    private OutputFormats() {
    }
}
