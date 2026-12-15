import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draws the slim overview of dddlens, made for narrow screens: the name with the slogan in up to three lines (keys
 * {@code slogan1} to {@code slogan3}) and the subline in up to two ({@code subline1}, {@code subline2}), three
 * levels (reads, one model, shows), the state in
 * Git beside the model and the ways to run it. It writes four images into {@code docs/images}: English and German,
 * light and dark ({@code dddlens-overview-slim.svg}, {@code -slim-dark.svg}, {@code -slim.de.svg},
 * {@code -slim.de-dark.svg}). The texts of both languages come from {@code docs/images/src/overview-slim.tsv}; layout,
 * icons and colours are here, the colours those of the detailed overview and its dark variant.
 *
 * <pre>
 * java scripts/OverviewSlim.java            # writes the four images
 * java scripts/OverviewSlim.java --check    # only compares; exit code 1 if an image is outdated
 * </pre>
 *
 * A second argument names the root of the repository (default: the current folder). Needs only a JDK (25), no build.
 */
public final class OverviewSlim {

    private static final String IMAGES = "docs/images";

    private static final int W = 640;

    private static final int H = 1150;

    private static final int SLOGAN_LINE = 28;

    private static final int SUBLINE_LINE = 25;

    private static final String FONT = "-apple-system, 'Segoe UI', Helvetica, Arial, sans-serif";

    private OverviewSlim() {
    }

    /** Colours of one theme. */
    record Theme(String canvas, String border, String tile, String line, String fg, String sub, String muted,
            String teal, String chip, String chipFg, String lens0, String lens1, String pill, String dash) {
    }

    private static final Theme LIGHT = new Theme("#f8fafc", "#cbd5e1", "#ffffff", "#cbd5e1", "#0f172a", "#475569",
        "#64748b", "#0f766e", "#1e293b", "#f8fafc", "#ccfbf1", "#99f6e4", "#ffffff", "#475569");

    private static final Theme DARK = new Theme("#0d1117", "#30363d", "#161b22", "#30363d", "#e6edf3", "#9da7b3",
        "#8b949e", "#2dd4bf", "#2d333b", "#f8fafc", "#10302d", "#134e4a", "#161b22", "#9da7b3");

    /**
     * Writes or checks the four slim images.
     *
     * @param args {@code --check} to compare only, optionally followed by the root of the repository
     * @throws IOException if a file cannot be read or written
     */
    public static void main(final String[] args) throws IOException {
        final boolean check = args.length > 0 && "--check".equals(args[0]);
        final int rootIndex = check ? 1 : 0;
        final Path root = Path.of(args.length > rootIndex ? args[rootIndex] : ".").toAbsolutePath().normalize();
        final Map<String, String[]> texts = texts(root.resolve(IMAGES + "/src/overview-slim.tsv"));
        final List<String> problems = new ArrayList<>();
        for (final int language : new int[] {0, 1}) {
            for (final boolean dark : new boolean[] {false, true}) {
                final String name = "dddlens-overview-slim" + (language == 1 ? ".de" : "") + (dark ? "-dark" : "")
                    + ".svg";
                final String svg = svg(texts, language, dark ? DARK : LIGHT);
                final Path path = root.resolve(IMAGES).resolve(name);
                if (check) {
                    if (!Files.exists(path) || !Files.readString(path, StandardCharsets.UTF_8).equals(svg)) {
                        problems.add(IMAGES + "/" + name + " is outdated; run java scripts/OverviewSlim.java");
                    }
                } else {
                    Files.writeString(path, svg, StandardCharsets.UTF_8);
                    System.out.println("wrote " + IMAGES + "/" + name);
                }
            }
        }
        if (!problems.isEmpty()) {
            problems.forEach(problem -> System.err.println("overview-slim: " + problem));
            System.exit(1);
        }
        if (check) {
            System.out.println("slim overview is up to date");
        }
    }

    private static Map<String, String[]> texts(final Path file) throws IOException {
        final Map<String, String[]> texts = new LinkedHashMap<>();
        for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            // editors may drop the tabs of empty texts at the end of a line: missing texts are empty
            final String[] parts = line.split("\t", -1);
            if (parts.length > 3) {
                throw new IllegalArgumentException(file.getFileName() + ": expected key, English and German text "
                    + "separated by tabs: " + line);
            }
            texts.put(parts[0], new String[] {parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : ""});
        }
        return texts;
    }

    private static String esc(final String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String num(final double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    private static String fixed(final double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /** Simple icons around (0,0) in a box of about 28 x 28. */
    private static String icon(final String name, final Theme c) {
        final String s = "fill=\"none\" stroke=\"" + c.teal() + "\" stroke-width=\"2.2\" stroke-linecap=\"round\" "
            + "stroke-linejoin=\"round\"";
        final String f = "fill=\"" + c.teal() + "\"";
        return switch (name) {
            case "code" -> "<path " + s + " d=\"M-6,-9 L-14,0 L-6,9 M6,-9 L14,0 L6,9 M3,-12 L-3,12\"/>";
            case "bpmn" -> "<g " + s + "><circle cx=\"-11\" cy=\"0\" r=\"4\"/><rect x=\"-3\" y=\"-6\" width=\"11\" "
                + "height=\"12\" rx=\"2.5\"/><path d=\"M-7,0 L-3,0 M8,0 L10,0 M14,-4 L18,0 L14,4 L10,0 Z\"/></g>";
            case "contract" -> "<g " + s + "><path d=\"M-9,-13 L4,-13 L10,-7 L10,13 L-9,13 Z M4,-13 L4,-7 L10,-7\"/>"
                + "<path d=\"M-4,-2 L5,-2 M-4,3 L5,3 M-4,8 L2,8\"/></g>";
            case "ops" -> {
                final StringBuilder spokes = new StringBuilder();
                for (int a = 0; a < 360; a += 60) {
                    final double r = a * Math.PI / 180;
                    spokes.append("<path d=\"M").append(fixed(3 * Math.cos(r))).append(',')
                        .append(fixed(3 * Math.sin(r))).append(" L").append(fixed(13 * Math.cos(r))).append(',')
                        .append(fixed(13 * Math.sin(r))).append("\"/>");
                }
                yield "<g " + s + "><circle r=\"9\"/><circle r=\"3\"/>" + spokes + "</g>";
            }
            case "config" -> "<g " + s + "><path d=\"M-13,-8 L13,-8 M-13,0 L13,0 M-13,8 L13,8\"/></g>"
                + "<circle cx=\"-4\" cy=\"-8\" r=\"3.5\" " + f + "/><circle cx=\"6\" cy=\"0\" r=\"3.5\" " + f + "/>"
                + "<circle cx=\"-8\" cy=\"8\" r=\"3.5\" " + f + "/>";
            case "diagram" -> "<g " + s + "><rect x=\"-14\" y=\"-12\" width=\"11\" height=\"8\" rx=\"2\"/>"
                + "<rect x=\"3\" y=\"-12\" width=\"11\" height=\"8\" rx=\"2\"/><rect x=\"-5.5\" y=\"4\" width=\"11\" "
                + "height=\"8\" rx=\"2\"/><path d=\"M-3,-8 L3,-8 M-8.5,-4 L-2,4 M8.5,-4 L2,4\"/></g>";
            case "web" -> "<g " + s + "><rect x=\"-14\" y=\"-11\" width=\"28\" height=\"22\" rx=\"3\"/>"
                + "<path d=\"M-14,-4 L14,-4\"/></g><circle cx=\"-10\" cy=\"-7.5\" r=\"1.4\" " + f + "/>"
                + "<circle cx=\"-6\" cy=\"-7.5\" r=\"1.4\" " + f + "/><circle cx=\"-2\" cy=\"-7.5\" r=\"1.4\" " + f
                + "/>";
            case "report" -> "<g " + s + "><rect x=\"-10\" y=\"-12\" width=\"20\" height=\"25\" rx=\"2.5\"/>"
                + "<path d=\"M-4,-14 L4,-14 L4,-10 L-4,-10 Z\"/><path d=\"M-5,1 L-1,5 L6,-3\"/></g>";
            case "diff" -> "<g " + s + "><path d=\"M-12,-5 L11,-5 M6,-10 L11,-5 L6,0\"/>"
                + "<path d=\"M12,6 L-11,6 M-6,1 L-11,6 L-6,11\"/></g>";
            case "export" -> "<g " + s + "><path d=\"M-11,-1 L-11,12 L11,12 L11,-1\"/>"
                + "<path d=\"M0,5 L0,-13 M-6,-7 L0,-13 L6,-7\"/></g>";
            case "git" -> "<g " + s + "><circle cx=\"-7\" cy=\"-10\" r=\"3.5\"/><circle cx=\"-7\" cy=\"10\" r=\"3.5\"/>"
                + "<circle cx=\"8\" cy=\"-4\" r=\"3.5\"/><path d=\"M-7,-6.5 L-7,6.5 M8,-0.5 C8,6 -2,3 -5,7\"/></g>";
            default -> throw new IllegalArgumentException(name);
        };
    }

    private static String svg(final Map<String, String[]> texts, final int language, final Theme c) {
        final java.util.function.Function<String, String> t = key -> {
            final String[] text = texts.get(key);
            if (text == null) {
                throw new IllegalArgumentException("overview-slim.tsv: missing key " + key);
            }
            return text[language];
        };
        // the slogan under the name, one text per line; the rest of the image moves down by its height
        final List<String> slogan = new ArrayList<>();
        for (final String key : new String[] {"slogan1", "slogan2", "slogan3"}) {
            if (!t.apply(key).isEmpty()) {
                slogan.add(t.apply(key));
            }
        }
        final List<String> subline = new ArrayList<>();
        for (final String key : new String[] {"subline1", "subline2"}) {
            if (!t.apply(key).isEmpty()) {
                subline.add(t.apply(key));
            }
        }
        final int sublineTop = 100 + slogan.size() * SLOGAN_LINE + 6;
        final int dy = (slogan.isEmpty() ? 0 : slogan.size() * SLOGAN_LINE + 8)
            + (subline.isEmpty() ? 0 : subline.size() * SUBLINE_LINE + 6);
        final int h = H + dy;
        final List<String> p = new ArrayList<>();
        final String aria = esc(t.apply("aria"));
        p.add("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + W + " " + h + "\" width=\"" + W
            + "\" height=\"" + h + "\" role=\"img\" aria-label=\"" + aria + "\">");
        p.add("  <title>" + aria + "</title>");
        p.add("  <defs>\n"
            + "    <marker id=\"arr\" viewBox=\"0 0 10 10\" refX=\"9\" refY=\"5\" markerWidth=\"7\" markerHeight=\"7\" "
            + "orient=\"auto-start-reverse\">\n"
            + "      <path d=\"M0,0 L10,5 L0,10 z\" fill=\"" + c.sub() + "\"/>\n"
            + "    </marker>\n"
            + "    <linearGradient id=\"lens\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"1\">\n"
            + "      <stop offset=\"0\" stop-color=\"" + c.lens0() + "\"/>\n"
            + "      <stop offset=\"1\" stop-color=\"" + c.lens1() + "\"/>\n"
            + "    </linearGradient>\n"
            + "  </defs>");
        p.add("  <rect x=\"0\" y=\"0\" width=\"" + W + "\" height=\"" + h + "\" rx=\"18\" fill=\"" + c.canvas() + "\"/>");
        p.add("  <rect x=\"0.5\" y=\"0.5\" width=\"" + (W - 1) + "\" height=\"" + (h - 1)
            + "\" rx=\"18\" fill=\"none\" stroke=\"" + c.border() + "\"/>");
        p.add("  <g font-family=\"" + FONT + "\" fill=\"" + c.fg() + "\">");
        p.add("    <text x=\"40\" y=\"62\" font-size=\"32\" font-weight=\"700\">dddlens</text>");
        for (int i = 0; i < slogan.size(); i++) {
            p.add("    <text x=\"40\" y=\"" + (100 + i * SLOGAN_LINE) + "\" font-size=\"21\""
                + (i == 0 ? " font-weight=\"600\"" : "") + " fill=\"" + (i == 0 ? c.teal() : c.sub()) + "\">"
                + esc(slogan.get(i)) + "</text>");
        }
        for (int i = 0; i < subline.size(); i++) {
            p.add("    <text x=\"40\" y=\"" + (sublineTop + i * SUBLINE_LINE) + "\" font-size=\"19\" fill=\""
                + c.muted() + "\">" + esc(subline.get(i)) + "</text>");
        }
        p.add("    <g transform=\"translate(0 " + dy + ")\">");

        // reads
        section(p, c, 112, t.apply("reads"), t.apply("readsSub"));
        final String[] rows = {"code", "bpmn", "contract", "ops", "config"};
        for (int i = 0; i < rows.length; i++) {
            final int y = 128 + i * 64;
            p.add("    <rect x=\"40\" y=\"" + y + "\" width=\"560\" height=\"54\" rx=\"12\" fill=\"" + c.tile()
                + "\" stroke=\"" + c.line() + "\"/>");
            p.add("    <g transform=\"translate(74 " + (y + 27) + ")\">" + icon(rows[i], c) + "</g>");
            p.add("    <text x=\"108\" y=\"" + (y + 35) + "\" font-size=\"22\" font-weight=\"700\">"
                + esc(t.apply(rows[i])) + "</text>");
            final String sub = t.apply(rows[i] + "Sub");
            if (!sub.isEmpty()) {
                p.add("    <text x=\"584\" y=\"" + (y + 34) + "\" font-size=\"19\" fill=\"" + c.sub()
                    + "\" text-anchor=\"end\">" + esc(sub) + "</text>");
            }
        }
        p.add("    <path d=\"M240,446 L240,486\" fill=\"none\" stroke=\"" + c.sub()
            + "\" stroke-width=\"2\" marker-end=\"url(#arr)\"/>");

        // one model
        p.add("    <path d=\"M240,490 C360,502 440,540 440,572 C440,604 360,642 240,654 C120,642 40,604 40,572 "
            + "C40,540 120,502 240,490 Z\" fill=\"url(#lens)\" stroke=\"" + c.teal() + "\" stroke-width=\"2\"/>");
        p.add("    <text x=\"240\" y=\"540\" font-size=\"15\" font-weight=\"700\" letter-spacing=\"1.5\" fill=\""
            + c.teal() + "\" text-anchor=\"middle\">" + esc(t.apply("model")) + "</text>");
        final String[] pills = {t.apply("roles"), t.apply("architecture"), t.apply("system")};
        final long[] widths = new long[pills.length];
        long sum = 0;
        for (int i = 0; i < pills.length; i++) {
            widths[i] = Math.round(pills[i].length() * 10.2 + 30);
            sum += widths[i];
        }
        double x = 240 - (sum + 10.0 * (pills.length - 1)) / 2;
        for (int i = 0; i < pills.length; i++) {
            p.add("    <rect x=\"" + num(x) + "\" y=\"556\" width=\"" + widths[i] + "\" height=\"38\" rx=\"19\" fill=\""
                + c.pill() + "\" stroke=\"" + c.teal() + "\" stroke-width=\"1.6\"/>");
            p.add("    <text x=\"" + num(x + widths[i] / 2.0) + "\" y=\"581\" font-size=\"18\" font-weight=\"600\" "
                + "text-anchor=\"middle\">" + esc(pills[i]) + "</text>");
            x += widths[i] + 10;
        }
        // state in Git, beside the model
        p.add("    <path d=\"M440,572 L462,572\" fill=\"none\" stroke=\"" + c.dash()
            + "\" stroke-width=\"1.6\" stroke-dasharray=\"4 4\"/>");
        p.add("    <rect x=\"462\" y=\"508\" width=\"138\" height=\"128\" rx=\"12\" fill=\"none\" stroke=\"" + c.dash()
            + "\" stroke-width=\"1.6\" stroke-dasharray=\"5 4\"/>");
        p.add("    <g transform=\"translate(531 540)\">" + icon("git", c) + "</g>");
        p.add("    <text x=\"531\" y=\"590\" font-size=\"18\" font-weight=\"700\" text-anchor=\"middle\">"
            + esc(t.apply("git")) + "</text>");
        p.add("    <text x=\"531\" y=\"614\" font-size=\"16\" fill=\"" + c.sub() + "\" text-anchor=\"middle\">"
            + esc(t.apply("gitSub")) + "</text>");
        p.add("    <path d=\"M240,656 L240,694\" fill=\"none\" stroke=\"" + c.sub()
            + "\" stroke-width=\"2\" marker-end=\"url(#arr)\"/>");

        // shows: two columns, the third tile across both
        section(p, c, 726, t.apply("shows"), "");
        tile(p, c, 40, 742, 272, "diagram", t.apply("diagram"));
        tile(p, c, 328, 742, 272, "web", t.apply("web"));
        tile(p, c, 40, 812, 560, "report", t.apply("report"));
        tile(p, c, 40, 882, 272, "diff", t.apply("diff"));
        tile(p, c, 328, 882, 272, "export", t.apply("export"));

        // runs as
        p.add("    <line x1=\"40\" y1=\"968\" x2=\"600\" y2=\"968\" stroke=\"" + c.line() + "\"/>");
        section(p, c, 1000, t.apply("run"), "");
        final String[] chips = {t.apply("maven"), t.apply("cli"), t.apply("ui"), t.apply("container")};
        for (int i = 0; i < chips.length; i++) {
            final int x0 = 40 + (i % 2) * 288;
            final int y0 = 1016 + (i / 2) * 58;
            p.add("    <rect x=\"" + x0 + "\" y=\"" + y0 + "\" width=\"272\" height=\"46\" rx=\"10\" fill=\"" + c.chip()
                + "\"/>");
            p.add("    <text x=\"" + (x0 + 136) + "\" y=\"" + (y0 + 30) + "\" font-size=\"19\" font-weight=\"700\" "
                + "fill=\"" + c.chipFg() + "\" text-anchor=\"middle\">" + esc(chips[i]) + "</text>");
        }
        p.add("    </g>");
        p.add("  </g>");
        p.add("</svg>");
        return String.join("\n", p) + "\n";
    }

    private static void section(final List<String> p, final Theme c, final int y, final String label,
            final String sub) {
        p.add("    <text x=\"40\" y=\"" + y + "\" font-size=\"15\" font-weight=\"700\" letter-spacing=\"1.5\" fill=\""
            + c.muted() + "\">" + esc(label) + "</text>");
        if (!sub.isEmpty()) {
            p.add("    <text x=\"600\" y=\"" + y + "\" font-size=\"18\" fill=\"" + c.muted()
                + "\" text-anchor=\"end\">" + esc(sub) + "</text>");
        }
    }

    private static void tile(final List<String> p, final Theme c, final int x0, final int y0, final int w,
            final String icon, final String label) {
        p.add("    <rect x=\"" + x0 + "\" y=\"" + y0 + "\" width=\"" + w + "\" height=\"58\" rx=\"12\" fill=\""
            + c.tile() + "\" stroke=\"" + c.line() + "\"/>");
        p.add("    <g transform=\"translate(" + (x0 + 34) + " " + (y0 + 29) + ")\">" + icon(icon, c) + "</g>");
        p.add("    <text x=\"" + (x0 + 68) + "\" y=\"" + (y0 + 37) + "\" font-size=\"22\" font-weight=\"700\">"
            + esc(label) + "</text>");
    }
}
