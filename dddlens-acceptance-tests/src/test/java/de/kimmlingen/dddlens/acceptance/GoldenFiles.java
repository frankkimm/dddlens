package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares rendered text files with versioned golden files. With {@code -Ddddlens.updateGolden=true} the golden
 * files are rewritten instead; the change must then be reviewed as a diff.
 */
final class GoldenFiles {

    private static final Path GOLDEN = Path.of(System.getProperty("golden.dir", "src/test/resources/golden"));

    private static final boolean UPDATE = Boolean.getBoolean("dddlens.updateGolden");

    /** What a page loads from the net: scripts, style sheets, images and fonts with an address of their own. */
    private static final Pattern EXTERNAL = Pattern.compile("<(?:script|img|link|source|iframe)\\b[^>]*\\b(?:src|href)"
        + "\\s*=\\s*[\"']?(?:https?:)?//[^\"'\\s>]*|@import\\s+(?:url\\()?[\"']?(?:https?:)?//[^\"')\\s]*"
        + "|url\\(\\s*[\"']?(?:https?:)?//[^\"')\\s]*", Pattern.CASE_INSENSITIVE);

    /** Placeholder of the running dddlens version, so that a new version does not change the golden files. */
    static final String VERSION_PLACEHOLDER = "${dddlens.version}";

    private GoldenFiles() {
    }

    /**
     * Compares all files with the given extensions below {@code actual} with the golden files of {@code name}.
     *
     * @param actual     output directory of a run
     * @param name       name of the golden file set
     * @param extensions file extensions to compare, e.g. {@code .nomnoml}
     * @throws IOException if a file cannot be read
     */
    static void assertMatches(final Path actual, final String name, final Set<String> extensions)
            throws IOException {
        assertMatches(actual, GOLDEN.resolve(name), name, extensions);
    }

    /**
     * Compares all files with the given extensions below {@code actual} with the golden files in a directory.
     *
     * @param actual     output directory of a run
     * @param expected   directory of the golden files
     * @param name       name of the golden file set in messages
     * @param extensions file extensions to compare
     * @throws IOException if a file cannot be read
     */
    static void assertMatches(final Path actual, final Path expected, final String name,
            final Set<String> extensions) throws IOException {
        final List<Path> actualFiles = files(actual, extensions);
        for (final Path file : actualFiles) {
            assertVersionFreeImage(name, actual.relativize(file).toString(), read(file));
        }
        for (final Path file : files(actual, Set.of(".html"))) {
            assertNothingFromTheNet(name, actual.relativize(file).toString(), read(file));
        }
        if (UPDATE) {
            for (final Path file : files(expected, extensions)) {
                Files.delete(file);
            }
            for (final Path file : actualFiles) {
                final Path target = expected.resolve(actual.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.writeString(target, withPlaceholder(read(file)), StandardCharsets.UTF_8);
            }
            return;
        }
        assertThat(relative(actual, actualFiles))
            .as("files of %s", name)
            .containsExactlyElementsOf(relative(expected, files(expected, extensions)));
        for (final Path file : actualFiles) {
            final String relative = actual.relativize(file).toString();
            assertThat(withPlaceholder(read(file)))
                .as("%s/%s (update with -Ddddlens.updateGolden=true)", name, relative)
                .isEqualTo(read(expected.resolve(relative)));
        }
    }

    /**
     * Fails for a page that loads a script, a style sheet, an image or a font from the net: the pages of dddlens
     * must work without internet access and load their scripts from the folder {@code assets} next to the outputs.
     * Links a reader follows, e.g. into the sources on the Git host, are allowed.
     *
     * @param name     name of the golden file set in messages
     * @param relative path of the page below the output directory
     * @param text     content of the page
     */
    static void assertNothingFromTheNet(final String name, final String relative, final String text) {
        assertThat(EXTERNAL.matcher(text).results().map(MatchResult::group).toList())
            .as("%s/%s loads from the net", name, relative).isEmpty();
    }

    /**
     * Fails for an image that shows the running dddlens version. The placeholder replaces only the text: the
     * renderer lays the text out for its length, so the golden image would differ with every release version.
     *
     * @param name     name of the golden file set in messages
     * @param relative path of the file below the output directory
     * @param text     content of the file
     */
    static void assertVersionFreeImage(final String name, final String relative, final String text) {
        if (relative.endsWith(".svg")) {
            assertThat(text)
                .as("%s/%s shows the dddlens version, set display.versions: none for compared images", name,
                    relative)
                .doesNotContain("dddlens " + DddlensRunner.version());
        }
    }

    /**
     * Compares two output directories file by file.
     *
     * @param first      first directory
     * @param second     second directory
     * @param extensions file extensions to compare
     * @throws IOException if a file cannot be read
     */
    static void assertSameContent(final Path first, final Path second, final Set<String> extensions)
            throws IOException {
        final List<Path> firstFiles = files(first, extensions);
        assertThat(relative(second, files(second, extensions))).containsExactlyElementsOf(relative(first, firstFiles));
        for (final Path file : firstFiles) {
            final String relative = first.relativize(file).toString();
            assertThat(Files.readAllBytes(second.resolve(relative))).as(relative)
                .isEqualTo(Files.readAllBytes(file));
        }
    }

    /**
     * Compares the outputs of a workspace run with those of a single run, apart from name and version of the
     * application: a single run without project does not know them, so its footers and model export lack them. Only
     * the workspace writes a system overview, so the link to it on the entry page of the application is left out too.
     *
     * @param single     outputs of the single run
     * @param workspace  outputs of the application in the workspace run
     * @param extensions file extensions to compare
     * @throws IOException if a file cannot be read
     */
    static void assertSameContentApartFromApplicationVersion(final Path single, final Path workspace,
            final Set<String> extensions) throws IOException {
        final List<Path> singleFiles = files(single, extensions);
        assertThat(relative(workspace, files(workspace, extensions)))
            .containsExactlyElementsOf(relative(single, singleFiles));
        for (final Path file : singleFiles) {
            final String relative = single.relativize(file).toString();
            // the architecture page names the application, which only the workspace knows; it must exist in both
            if (file.getFileName().toString().equals("architecture.html")) {
                continue;
            }
            // the diagram page names the application in its title and below it, as only the workspace knows it
            assertThat(withoutApplicationVersion(withoutTitle(read(workspace.resolve(relative))))).as(relative)
                .isEqualTo(withoutApplicationVersion(withoutTitle(read(file))));
        }
    }

    private static String withoutTitle(final String text) {
        return text.replaceFirst("\\A# [^\\n]* \\S diagrams\\r?\\n\\r?\\n[^\\n]*\\n", "")
            .replaceFirst("<title>[^<]* \\S diagrams</title>", "<title></title>")
            .replaceFirst("<h1>[^<]* \\S diagrams</h1>\\r?\\n<p>[^<]*</p>", "<h1></h1>")
            .replaceFirst(" \\S <a href=\"[^\"]*system/index\\.html\">[^<]*</a>", "");
    }

    private static String withoutApplicationVersion(final String text) {
        return text.replaceAll("(?m)^((?:<script[^>]*>)?// versions: |right footer |<footer style=[^>]*>)\\S+ \\S+ · ",
                "$1")
            .replaceAll("(?m)^    \"version\": \"[^\"]*\",\n", "")
            .replaceAll("(?m)^<p><a href=\"[^\"]*system/index\\.html\">[^<]*</a></p>\r?\n", "");
    }

    private static List<Path> files(final Path directory, final Set<String> extensions) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.walk(directory)) {
            return stream.filter(Files::isRegularFile)
                .filter(file -> !file.toString().contains("enhanced-classes"))
                .filter(file -> extensions.stream().anyMatch(extension -> file.toString().endsWith(extension)))
                .sorted()
                .toList();
        }
    }

    private static List<String> relative(final Path base, final List<Path> files) {
        final List<String> names = new ArrayList<>();
        files.forEach(file -> names.add(base.relativize(file).toString().replace('\\', '/')));
        return names;
    }

    /**
     * Replaces the running dddlens version by {@link #VERSION_PLACEHOLDER}.
     *
     * @param text text of an output
     * @return the text with the placeholder
     */
    static String withPlaceholder(final String text) {
        return text.replace("dddlens " + DddlensRunner.version(), "dddlens " + VERSION_PLACEHOLDER)
            .replace("\"dddlens\": \"" + DddlensRunner.version() + "\"",
                "\"dddlens\": \"" + VERSION_PLACEHOLDER + "\"")
            .replace("\"version\": \"" + DddlensRunner.version() + "\",\n        \"origin\": \"built-in\"",
                "\"version\": \"" + VERSION_PLACEHOLDER + "\",\n        \"origin\": \"built-in\"")
            .replace("\"generatorVersion\": \"" + DddlensRunner.version() + "\"",
                "\"generatorVersion\": \"" + VERSION_PLACEHOLDER + "\"")
            .replace("| dddlens | " + DddlensRunner.version() + " | " + DddlensRunner.version() + " |",
                "| dddlens | " + VERSION_PLACEHOLDER + " | " + VERSION_PLACEHOLDER + " |")
            .replace("| dddlens | " + DddlensRunner.version() + " |", "| dddlens | " + VERSION_PLACEHOLDER + " |")
            .replace("\"name\": \"dddlens\",\n    \"version\": \"" + DddlensRunner.version() + "\"",
                "\"name\": \"dddlens\",\n    \"version\": \"" + VERSION_PLACEHOLDER + "\"");
    }

    private static String read(final Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
