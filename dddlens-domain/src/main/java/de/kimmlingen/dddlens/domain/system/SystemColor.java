package de.kimmlingen.dddlens.domain.system;

import java.util.List;
import java.util.Objects;

/**
 * The color of a system in all drawings: the outline of its boxes and its entry in the legend.
 *
 * @param index position in the palette, from 0
 * @param hex   the color, e.g. {@code #0A47B5}
 */
public record SystemColor(int index, String hex) {

    /**
     * The palette: eight dark colors of clearly different hues, in the order they are given: blue, orange, green,
     * purple and red first, as they differ most, then teal, magenta and olive. nomnoml draws the text of a box in the
     * color of its outline, so each color keeps a contrast of at least 4.5:1 (WCAG AA for text) against every fill of
     * the boxes, the strong green of the core domain included.
     */
    public static final List<String> PALETTE = List.of("#0A47B5", "#853D00", "#0F5E12", "#6F27A8", "#A3111B",
        "#00595C", "#93166F", "#525500");

    /**
     * Validates.
     *
     * @param index not negative
     * @param hex   not {@code null}
     */
    public SystemColor {
        Objects.requireNonNull(hex, "hex");
        if (index < 0) {
            throw new IllegalArgumentException("index must not be negative");
        }
    }

    /**
     * The color at a position; after the last color of the palette the colors repeat.
     *
     * @param position the position of the system in the order of the names, from 0
     * @return the color
     */
    public static SystemColor at(final int position) {
        final int index = position % PALETTE.size();
        return new SystemColor(index, PALETTE.get(index));
    }
}
