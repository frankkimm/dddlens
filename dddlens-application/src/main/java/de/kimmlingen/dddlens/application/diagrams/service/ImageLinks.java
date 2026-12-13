package de.kimmlingen.dddlens.application.diagrams.service;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts links into an image drawn by bpmn-js: every element with a target is wrapped in {@code <a>}. The elements are
 * found by their attribute {@code data-element-id}; an element without target stays as it is.
 */
final class ImageLinks {

    private static final Pattern ELEMENT = Pattern.compile(
        "<g class=\"djs-element[^\"]*\" data-element-id=\"([^\"]+)\"");
    private static final Pattern TAG = Pattern.compile("<(/?)g\\b[^>]*?(/?)>");

    private ImageLinks() {
    }

    /**
     * Wraps the elements with a target in links.
     *
     * @param svg     the image
     * @param targets target by identifier of the element; relative to the image
     * @return the image with links; unchanged without targets
     */
    static String wrap(final String svg, final Map<String, String> targets) {
        if (targets.isEmpty()) {
            return svg;
        }
        final StringBuilder out = new StringBuilder(svg.length() + targets.size() * 64);
        final Matcher element = ELEMENT.matcher(svg);
        int done = 0;
        while (element.find(done)) {
            final String target = targets.get(unescape(element.group(1)));
            if (target == null) {
                out.append(svg, done, element.end());
                done = element.end();
                continue;
            }
            final int end = closing(svg, element.start());
            if (end < 0) {
                break;
            }
            out.append(svg, done, element.start()).append("<a href=\"").append(escape(target)).append("\">")
                .append(svg, element.start(), end).append("</a>");
            done = end;
        }
        out.append(svg, done, svg.length());
        return out.toString();
    }

    /** The position after the {@code </g>} that closes the {@code <g>} starting at {@code start}; -1 if none. */
    private static int closing(final String svg, final int start) {
        final Matcher tag = TAG.matcher(svg);
        int depth = 0;
        int from = start;
        while (tag.find(from)) {
            if (!tag.group(1).isEmpty()) {
                depth--;
            } else if (tag.group(2).isEmpty()) {
                depth++;
            }
            if (depth == 0) {
                return tag.end();
            }
            from = tag.end();
        }
        return -1;
    }

    private static String unescape(final String value) {
        return value.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String escape(final String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }
}
