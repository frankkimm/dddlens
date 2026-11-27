package de.kimmlingen.dddlens.acceptance;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Boxes and frames of a rendered diagram, read from its SVG, to find boxes that partly cover each other: a box lies
 * either completely inside a frame or completely outside of it.
 */
final class SvgBoxes {

    private static final Pattern PLANTUML_GROUP = Pattern.compile("<g class=\"(?:cluster|entity)\"[^>]*?"
        + "id=\"(?:cluster|entity)_([^\"]+)\"[^>]*>\\s*<rect[^>]*?height=\"([\\d.]+)\"[^>]*?width=\"([\\d.]+)\" "
        + "x=\"([\\d.-]+)\" y=\"([\\d.-]+)\"");

    private static final Pattern TAG = Pattern.compile("<(/?)(g|rect)\\b([^>]*?)/?>");

    private static final Pattern TRANSLATE = Pattern.compile("translate\\(([\\d.-]+),\\s*([\\d.-]+)\\)");

    private static final double TOLERANCE = 0.5;

    private SvgBoxes() {
    }

    /**
     * Returns the pairs of boxes that partly cover each other.
     *
     * @param svg the SVG of a diagram rendered from PlantUML ({@code plantUml}) or from nomnoml
     * @param plantUml {@code true} for an image rendered from PlantUML
     * @return the pairs as text, empty if no box partly covers another
     */
    static List<String> overlaps(final String svg, final boolean plantUml) {
        final List<Box> boxes = plantUml ? plantUml(svg) : nomnoml(svg);
        final List<String> overlaps = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                final Box a = boxes.get(i);
                final Box b = boxes.get(j);
                if (a.intersects(b) && !a.contains(b) && !b.contains(a)) {
                    overlaps.add(a.name() + " / " + b.name());
                }
            }
        }
        return overlaps;
    }

    /** Frames and classes of PlantUML: a group of the class {@code cluster} or {@code entity} with its rectangle. */
    private static List<Box> plantUml(final String svg) {
        final List<Box> boxes = new ArrayList<>();
        final Matcher matcher = PLANTUML_GROUP.matcher(svg);
        while (matcher.find()) {
            boxes.add(new Box(matcher.group(1), number(matcher.group(4)), number(matcher.group(5)),
                number(matcher.group(3)), number(matcher.group(2))));
        }
        return boxes;
    }

    /** Rectangles of nomnoml with a name, moved by the translations of the groups around them. */
    private static List<Box> nomnoml(final String svg) {
        final List<Box> boxes = new ArrayList<>();
        final Deque<double[]> offsets = new ArrayDeque<>();
        offsets.push(new double[] {0, 0});
        final Matcher tags = TAG.matcher(svg);
        while (tags.find()) {
            final boolean closing = !tags.group(1).isEmpty();
            final String attributes = tags.group(3);
            if (tags.group(2).equals("g")) {
                if (closing) {
                    offsets.pop();
                } else {
                    final double[] base = offsets.peek();
                    final Matcher translate = TRANSLATE.matcher(attributes);
                    offsets.push(translate.find() ? new double[] {base[0] + number(translate.group(1)),
                        base[1] + number(translate.group(2))} : base);
                }
            } else if (!closing && attributes.contains("data-name=")) {
                final double[] base = offsets.peek();
                boxes.add(new Box(attribute(attributes, "data-name"), base[0] + number(attribute(attributes, "x")),
                    base[1] + number(attribute(attributes, "y")), number(attribute(attributes, "width")),
                    number(attribute(attributes, "height"))));
            }
        }
        return boxes;
    }

    private static String attribute(final String attributes, final String name) {
        final Matcher matcher = Pattern.compile("\\b" + name + "=\"([^\"]*)\"").matcher(attributes);
        return matcher.find() ? matcher.group(1) : "0";
    }

    private static double number(final String text) {
        return Double.parseDouble(text);
    }

    /** A box in absolute coordinates. */
    private record Box(String name, double x, double y, double width, double height) {

        boolean contains(final Box other) {
            return other.x >= x - TOLERANCE && other.y >= y - TOLERANCE
                && other.x + other.width <= x + width + TOLERANCE && other.y + other.height <= y + height + TOLERANCE;
        }

        boolean intersects(final Box other) {
            return other.x < x + width - TOLERANCE && x < other.x + other.width - TOLERANCE
                && other.y < y + height - TOLERANCE && y < other.y + other.height - TOLERANCE;
        }
    }
}
