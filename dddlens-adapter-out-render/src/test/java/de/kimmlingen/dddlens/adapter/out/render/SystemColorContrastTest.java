package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.system.SystemColor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Colors of the systems on the fills of the boxes")
class SystemColorContrastTest {

    /** WCAG 2 level AA for normal text: nomnoml draws the text of a box in the color of its outline. */
    private static final double TEXT_CONTRAST = 4.5;

    /** Least distance in RGB between two colors of the palette, so that outlines stay apart. */
    private static final double MIN_DISTANCE = 50;

    private static double channel(final int value) {
        final double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** The relative luminance of WCAG 2. */
    private static double luminance(final String hex) {
        final int rgb = Integer.parseInt(hex.substring(1), 16);
        return 0.2126 * channel(rgb >> 16 & 0xFF) + 0.7152 * channel(rgb >> 8 & 0xFF) + 0.0722 * channel(rgb & 0xFF);
    }

    private static double contrast(final String first, final String second) {
        final double a = luminance(first);
        final double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    @Test
    @DisplayName("keeps text in each color of the palette readable on every fill of a box (WCAG AA, 4.5:1)")
    void shouldKeepTextReadableOnEveryFill() {
        assertThat(SystemDiagrams.fills()).contains("#A9D18E", "#D5E8D4", "#DAE8FC", "#EAEAEA", "#F5F5F5",
            "#F8CECC", "#FFF2CC", "#FFFFFF");
        for (final String color : SystemColor.PALETTE) {
            for (final String fill : SystemDiagrams.fills()) {
                assertThat(contrast(color, fill)).as(color + " on " + fill).isGreaterThanOrEqualTo(TEXT_CONTRAST);
            }
        }
    }

    @Test
    @DisplayName("keeps the eight colors apart from each other")
    void shouldKeepTheColorsApart() {
        assertThat(SystemColor.PALETTE).hasSize(8).doesNotHaveDuplicates();
        for (int i = 0; i < SystemColor.PALETTE.size(); i++) {
            for (int j = i + 1; j < SystemColor.PALETTE.size(); j++) {
                assertThat(distance(SystemColor.PALETTE.get(i), SystemColor.PALETTE.get(j)))
                    .as(SystemColor.PALETTE.get(i) + " and " + SystemColor.PALETTE.get(j))
                    .isGreaterThanOrEqualTo(MIN_DISTANCE);
            }
        }
    }

    @Test
    @DisplayName("escapes the titles of the catalogue in the legends of nomnoml and PlantUML")
    void shouldEscapeTitlesOfTheLegend() {
        assertThat(SystemDiagrams.nomnomlText("Shop | Web [EU]; \\x")).isEqualTo("Shop \\| Web \\[EU\\]\\; \\\\x");
        assertThat(SystemDiagrams.plantUmlCell("Shop | Web")).isEqualTo("Shop <U+007C> Web");
    }

    /** The distance of two colors in RGB, at least that of the closest pair of the palette. */
    private static double distance(final String first, final String second) {
        final int a = Integer.parseInt(first.substring(1), 16);
        final int b = Integer.parseInt(second.substring(1), 16);
        return Math.sqrt(Math.pow((a >> 16 & 0xFF) - (b >> 16 & 0xFF), 2) + Math.pow((a >> 8 & 0xFF) - (b >> 8 & 0xFF),
            2) + Math.pow((a & 0xFF) - (b & 0xFF), 2));
    }
}
