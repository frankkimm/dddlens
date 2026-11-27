import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the overview of dddlens in one place. From the English light overview image
 * ({@code docs/images/dddlens-overview.svg}) it derives the German and the dark images, with the rules in
 * {@code docs/images/src} (texts in {@code overview.de.tsv}, colours in {@code overview.dark.tsv}). From
 * {@code docs/site/overview.tsv}, the source of the tiles on the start page of the GitHub Pages, it writes the
 * sections between the overview markers of {@code README.md} and {@code README.de.md}.
 *
 * <pre>
 * java scripts/Overview.java            # writes the derived images and the README sections
 * java scripts/Overview.java --check    # only compares; exit code 1 if something is outdated
 * </pre>
 *
 * Both modes fail when an image rule finds nothing to replace, e.g. after a text of the English image changed without
 * its German counterpart. A second argument names the root of the repository (default: the current folder).
 */
public final class Overview {

    private static final String IMAGES = "docs/images";

    private static final String START = "<!-- overview:start, written by scripts/Overview.java from docs/site/overview.tsv -->";

    private static final String END = "<!-- overview:end -->";

    private Overview() {
    }

    /** A replacement; {@code element} restricts it to the lines with that element, {@code *} means every line. */
    record Rule(String element, String from, String to) {
    }

    /** One line of the overview: language, kind ({@code feature}, {@code use}, {@code scope}), tag, title, text. */
    record Entry(String language, String kind, String tag, String title, String text) {
    }

    /** Headings of the README section per language. */
    record Headings(String features, String area, String does, String goodFor, String scope) {
    }

    private static final Map<String, Headings> HEADINGS = Map.of(
        "en", new Headings("Features", "Area", "What dddlens does", "Good for", "Scope and limits"),
        "de", new Headings("Was dddlens bietet", "Bereich", "Was dddlens tut", "Wofür es sich eignet",
            "Umfang und Grenzen"));

    /**
     * Writes or checks the derived images and the README sections.
     *
     * @param args {@code --check} to compare only, optionally followed by the root of the repository
     * @throws IOException if a file cannot be read or written
     */
    public static void main(final String[] args) throws IOException {
        final boolean check = args.length > 0 && "--check".equals(args[0]);
        final int rootIndex = check ? 1 : 0;
        final Path root = Path.of(args.length > rootIndex ? args[rootIndex] : ".").toAbsolutePath().normalize();
        final List<String> problems = new ArrayList<>();
        final Map<String, String> derived = new LinkedHashMap<>();
        images(root, problems).forEach((name, text) -> derived.put(IMAGES + "/" + name, text));
        final List<Entry> entries = entries(root.resolve("docs/site/overview.tsv"));
        derived.put("README.md", readme(root.resolve("README.md"), entries, "en", problems));
        derived.put("README.de.md", readme(root.resolve("README.de.md"), entries, "de", problems));
        for (final Map.Entry<String, String> file : derived.entrySet()) {
            final Path path = root.resolve(file.getKey());
            if (check) {
                if (!Files.exists(path) || !Files.readString(path, StandardCharsets.UTF_8).equals(file.getValue())) {
                    problems.add(file.getKey() + " is outdated; run java scripts/Overview.java");
                }
            } else {
                Files.writeString(path, file.getValue(), StandardCharsets.UTF_8);
                System.out.println("wrote " + file.getKey());
            }
        }
        if (!problems.isEmpty()) {
            problems.stream().distinct().forEach(problem -> System.err.println("overview: " + problem));
            System.exit(1);
        }
        if (check) {
            System.out.println("overview is up to date");
        }
    }

    private static Map<String, String> images(final Path root, final List<String> problems) throws IOException {
        final Path images = root.resolve(IMAGES);
        final String english = Files.readString(images.resolve("dddlens-overview.svg"), StandardCharsets.UTF_8);
        final List<Rule> german = rules(images.resolve("src/overview.de.tsv"));
        final List<Rule> dark = rules(images.resolve("src/overview.dark.tsv"));
        final String germanImage = apply(english, german, "overview.de.tsv", problems);
        final Map<String, String> result = new LinkedHashMap<>();
        result.put("dddlens-overview.de.svg", germanImage);
        result.put("dddlens-overview-dark.svg", apply(english, dark, "overview.dark.tsv", problems));
        result.put("dddlens-overview.de-dark.svg", apply(germanImage, dark, "overview.dark.tsv", problems));
        return result;
    }

    private static List<String[]> table(final Path file, final int columns) throws IOException {
        final List<String[]> rows = new ArrayList<>();
        for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            final String[] parts = line.split("\t", -1);
            if (parts.length != columns) {
                throw new IllegalArgumentException(file.getFileName() + ": expected " + columns
                    + " columns separated by tabs: " + line);
            }
            rows.add(parts);
        }
        return rows;
    }

    private static List<Rule> rules(final Path file) throws IOException {
        final List<Rule> rules = new ArrayList<>();
        for (final String[] row : table(file, 3)) {
            if (row[1].isEmpty()) {
                throw new IllegalArgumentException(file.getFileName() + ": empty text to replace");
            }
            rules.add(new Rule(row[0], row[1], row[2]));
        }
        return rules;
    }

    private static List<Entry> entries(final Path file) throws IOException {
        final List<Entry> entries = new ArrayList<>();
        for (final String[] row : table(file, 5)) {
            entries.add(new Entry(row[0], row[1], row[2], row[3], row[4]));
        }
        return entries;
    }

    private static String apply(final String text, final List<Rule> rules, final String name,
            final List<String> problems) {
        String result = text;
        for (final Rule rule : rules) {
            final String before = result;
            result = "*".equals(rule.element()) ? result.replace(rule.from(), rule.to()) : perLine(result, rule);
            if (result.equals(before)) {
                problems.add(name + ": nothing to replace for " + rule.from()
                    + ("*".equals(rule.element()) ? "" : " in <" + rule.element() + ">"));
            }
        }
        return result;
    }

    private static String perLine(final String text, final Rule rule) {
        final String marker = "<" + rule.element() + " ";
        final StringBuilder result = new StringBuilder(text.length());
        for (final String line : text.split("(?<=\n)")) {
            result.append(line.contains(marker) ? line.replace(rule.from(), rule.to()) : line);
        }
        return result.toString();
    }

    private static String readme(final Path file, final List<Entry> entries, final String language,
            final List<String> problems) throws IOException {
        final String text = Files.readString(file, StandardCharsets.UTF_8);
        final int start = text.indexOf(START);
        final int end = text.indexOf(END);
        if (start < 0 || end < start) {
            problems.add(file.getFileName() + " has no overview markers " + START + " … " + END);
            return text;
        }
        final Headings headings = HEADINGS.get(language);
        final StringBuilder section = new StringBuilder(START).append("\n## ").append(headings.features())
            .append("\n\n| ").append(headings.area()).append(" | ").append(headings.does()).append(" |\n|---|---|\n");
        entries.stream().filter(entry -> language.equals(entry.language()) && "feature".equals(entry.kind()))
            .forEach(entry -> section.append("| **").append(entry.title()).append("** | ").append(entry.text())
                .append(" |\n"));
        section.append("\n### ").append(headings.goodFor()).append("\n\n");
        list(section, entries, language, "use");
        section.append("\n### ").append(headings.scope()).append("\n\n");
        list(section, entries, language, "scope");
        return text.substring(0, start) + section + END + text.substring(end + END.length());
    }

    private static void list(final StringBuilder section, final List<Entry> entries, final String language,
            final String kind) {
        entries.stream().filter(entry -> language.equals(entry.language()) && kind.equals(entry.kind()))
            .forEach(entry -> section.append("- **").append(entry.title()).append(":** ").append(entry.text())
                .append('\n'));
    }
}
