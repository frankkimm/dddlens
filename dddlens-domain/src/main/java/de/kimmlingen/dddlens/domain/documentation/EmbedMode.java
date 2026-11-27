package de.kimmlingen.dddlens.domain.documentation;

/**
 * How a page shows a diagram.
 */
public enum EmbedMode {

    /** The image if the run rendered one, otherwise a link to the page of the diagram. */
    AUTO,
    /** The image; a link where the run rendered none. */
    SVG,
    /** Always a link to the page of the diagram. */
    LINK
}
