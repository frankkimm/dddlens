package de.kimmlingen.dddlens.adapter.out.renderer.plantuml;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * The font PlantUML measures and names its texts with: Liberation Sans 2.1.5 (SIL Open Font License 1.1), metrically
 * compatible with Arial. PlantUML measures texts with the fonts of the Java runtime; {@code sans-serif} is a different
 * font on every operating system, and so would be the width of every box. With this font the images are the same
 * everywhere; viewers without it show the texts in a similar font, stretched to the measured width.
 */
final class BundledFont {

    /** Name of the font family. */
    static final String NAME = "Liberation Sans";

    private static final List<String> FILES = List.of("LiberationSans-Regular.ttf", "LiberationSans-Bold.ttf",
        "LiberationSans-Italic.ttf", "LiberationSans-BoldItalic.ttf");

    private static boolean registered;

    private BundledFont() {
    }

    /**
     * Makes the font known to the Java runtime, once per class loader.
     *
     * @throws IllegalStateException if a font file is missing or cannot be read
     */
    static synchronized void register() {
        if (registered) {
            return;
        }
        final GraphicsEnvironment environment = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (final String file : FILES) {
            try (InputStream in = BundledFont.class.getResourceAsStream("fonts/" + file)) {
                if (in == null) {
                    throw new IllegalStateException("font file missing: " + file);
                }
                environment.registerFont(Font.createFont(Font.TRUETYPE_FONT, in));
            } catch (final IOException | FontFormatException e) {
                throw new IllegalStateException("cannot read font file " + file + ": " + e.getMessage(), e);
            }
        }
        registered = true;
    }
}
