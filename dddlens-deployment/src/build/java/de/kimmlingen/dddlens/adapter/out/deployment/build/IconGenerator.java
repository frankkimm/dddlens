package de.kimmlingen.dddlens.adapter.out.deployment.build;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.sourceforge.plantuml.klimt.sprite.SpriteGrayLevel;
import net.sourceforge.plantuml.klimt.sprite.SpriteUtils;
import org.apache.batik.transcoder.TranscoderException;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.ImageTranscoder;

/**
 * Writes the icons of the kinds of resources at build time: for each line of {@code kinds.txt} the icon with label,
 * the small icon without label and a PlantUML sprite, plus a list of the kinds with the origin of their icon.
 * Official icons come from the set of Kubernetes; the others are drawn in its style: a blue heptagon with a white
 * border, a white symbol of Tabler and the label below.
 *
 * <p>Run with {@code java IconGenerator.java <folder of the sources> <output folder>}.
 */
public final class IconGenerator {

    /** Size of the sprites in pixels. */
    static final int SPRITE = 48;

    private static final String HEPTAGON = heptagon();

    private IconGenerator() {
    }

    /**
     * Writes the icons.
     *
     * @param arguments folder of the sources, output folder
     * @throws IOException if a file cannot be read or written
     */
    public static void main(final String[] arguments) throws IOException {
        final Path sources = Path.of(arguments[0]);
        final Path output = Path.of(arguments[1]).resolve("META-INF/dddlens/icons");
        Files.createDirectories(output);
        final List<String> index = new ArrayList<>();
        for (final String line : Files.readAllLines(sources.resolve("kinds.txt"), StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            final String[] parts = line.strip().split("\\s+");
            final String kind = parts[0];
            final boolean official = "official".equals(parts[1]);
            final String svg = official ? official(read(sources.resolve("kubernetes/" + parts[2] + ".svg")), kind)
                : own(symbol(read(sources.resolve("tabler/" + parts[2] + ".svg"))), parts[3]);
            final String small = official ? official(read(sources.resolve("kubernetes-unlabeled/" + parts[2]
                + ".svg")), kind + "-small") : own(symbol(read(sources.resolve("tabler/" + parts[2] + ".svg"))), null);
            Files.writeString(output.resolve(kind + ".svg"), svg, StandardCharsets.UTF_8);
            Files.writeString(output.resolve(kind + ".small.svg"), small, StandardCharsets.UTF_8);
            Files.writeString(output.resolve(kind + ".sprite"), SpriteUtils.encodeCompressed(raster(small),
                "res_" + kind.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "_"),
                SpriteGrayLevel.GRAY_16).strip() + "\n", StandardCharsets.UTF_8);
            index.add(kind + "=" + (official ? "OFFICIAL" : "OWN"));
        }
        Files.writeString(output.resolve("icons.properties"), "# kind=origin of the icon, written by the build\n"
            + String.join("\n", index) + "\n", StandardCharsets.ISO_8859_1);
    }

    /** Cleans an icon of the Kubernetes set for embedding: no declaration, comments, editor data or fixed size. */
    static String official(final String text, final String prefix) {
        String svg = text.replaceAll("<\\?xml[^>]*>", "").replaceAll("(?s)<!--.*?-->", "")
            .replaceAll("(?s)<metadata.*?</metadata>", "").replaceAll("(?s)<sodipodi:namedview.*?/>", "")
            .replaceAll("(?s)<sodipodi:namedview.*?</sodipodi:namedview>", "")
            .replaceAll("\\s(sodipodi|inkscape):[a-zA-Z-]+=\"[^\"]*\"", "");
        svg = svg.replaceFirst("(<svg[^>]*?)\\s(width|height)=\"[^\"]*\"", "$1")
            .replaceFirst("(<svg[^>]*?)\\s(width|height)=\"[^\"]*\"", "$1");
        // identifiers made unique, so that several icons can stand in one page
        final String id = prefix.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "-");
        svg = svg.replaceAll("\\sid=\"([^\"]+)\"", " id=\"" + id + "-$1\"").replaceAll("url\\(#([^)]+)\\)",
            "url(#" + id + "-$1)").replaceAll("href=\"#([^\"]+)\"", "href=\"#" + id + "-$1\"");
        return svg.lines().map(String::strip).filter(line -> !line.isEmpty()).reduce((a, b) -> a + " " + b)
            .orElse("").replaceAll(">\\s+<", "><") + "\n";
    }

    /** Draws an icon in the style of the Kubernetes set. */
    static String own(final String symbol, final String label) {
        final StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\"")
            .append(" viewBox=\"0 0 100 100\">")
            .append("<polygon points=\"").append(HEPTAGON)
            .append("\" fill=\"#326ce5\" stroke=\"#fff\" stroke-width=\"5\"")
            .append(" stroke-linejoin=\"round\"/>")
            .append("<g transform=\"translate(29,").append(label == null ? 28 : 20)
            .append(") scale(1.75)\" fill=\"none\"")
            .append(" stroke=\"#fff\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\">")
            .append(symbol).append("</g>");
        if (label != null) {
            svg.append("<text x=\"50\" y=\"82\" text-anchor=\"middle\" font-family=\"Arial, sans-serif\"")
                .append(" font-size=\"15\" font-weight=\"bold\" fill=\"#fff\">").append(label).append("</text>");
        }
        return svg.append("</svg>\n").toString();
    }

    /** The drawing of a Tabler symbol without its frame. */
    static String symbol(final String text) {
        final Matcher inner = Pattern.compile("(?s)<svg[^>]*>(.*)</svg>").matcher(text.replaceAll("(?s)<!--.*?-->",
            ""));
        if (!inner.find()) {
            throw new IllegalArgumentException("no SVG");
        }
        return inner.group(1).lines().map(String::strip).filter(line -> !line.isEmpty())
            .reduce("", String::concat);
    }

    private static String heptagon() {
        final List<String> points = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            final double angle = -Math.PI / 2 + i * 2 * Math.PI / 7;
            points.add(String.format(Locale.ROOT, "%.2f,%.2f", 50 + 46 * Math.cos(angle), 52 + 46 * Math.sin(angle)));
        }
        return String.join(" ", points);
    }

    private static BufferedImage raster(final String svg) throws IOException {
        final BufferedImage[] image = new BufferedImage[1];
        final ImageTranscoder transcoder = new ImageTranscoder() {
            @Override
            public BufferedImage createImage(final int width, final int height) {
                return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            }

            @Override
            public void writeImage(final BufferedImage drawn, final TranscoderOutput output) {
                image[0] = drawn;
            }
        };
        transcoder.addTranscodingHint(ImageTranscoder.KEY_WIDTH, (float) SPRITE);
        transcoder.addTranscodingHint(ImageTranscoder.KEY_HEIGHT, (float) SPRITE);
        try {
            transcoder.transcode(new TranscoderInput(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8))),
                null);
        } catch (final TranscoderException e) {
            throw new IOException("cannot draw an icon: " + e.getMessage(), e);
        }
        return image[0];
    }

    private static String read(final Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
