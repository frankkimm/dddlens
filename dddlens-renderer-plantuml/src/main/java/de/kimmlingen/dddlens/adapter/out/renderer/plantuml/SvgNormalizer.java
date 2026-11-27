package de.kimmlingen.dddlens.adapter.out.renderer.plantuml;

import java.util.regex.Pattern;

/**
 * Normalises an SVG of PlantUML for files under version control: without the embedded source and the version of
 * PlantUML, with line ends {@code \n}. This changes the finished image, not a diagram text.
 */
final class SvgNormalizer {

    private static final Pattern SOURCE = Pattern.compile("<\\?plantuml-src [^?]*\\?>");

    private static final Pattern VERSION = Pattern.compile("<\\?plantuml [^?]*\\?>");

    private static final Pattern COMMENT = Pattern.compile("<!--[^>]*?(?:SRC=|PlantUML version)[\\s\\S]*?-->");

    private SvgNormalizer() {
    }

    /**
     * Normalises an SVG.
     *
     * @param svg the SVG as PlantUML writes it
     * @return the SVG without source and version, with line ends {@code \n}
     */
    static String normalize(final String svg) {
        String text = svg.replace("\r\n", "\n");
        text = SOURCE.matcher(text).replaceAll("");
        text = VERSION.matcher(text).replaceAll("");
        text = COMMENT.matcher(text).replaceAll("");
        return text;
    }
}
