package de.kimmlingen.dddlens.adapter.out.renderer.plantuml;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the Graphviz program {@code dot} installed on the machine: on the path, else at the places installers put it,
 * e.g. {@code C:\Program Files\Graphviz\bin} on Windows or {@code /opt/homebrew/bin} on macOS.
 */
final class LocalGraphviz {

    /** Text length from which a diagram counts as large: Graphviz as WebAssembly without JIT takes minutes there. */
    static final int LARGE_TEXT = 12_000;

    private static final List<String> USUAL_PLACES = List.of(
        "C:\\Program Files\\Graphviz\\bin", "C:\\Program Files (x86)\\Graphviz\\bin",
        "/opt/homebrew/bin", "/usr/local/bin", "/usr/bin");

    /** System property with the path of {@code dot} set in the settings of the computer. */
    static final String PROPERTY = "dddlens.graphviz.dot";

    private static volatile Optional<Path> found;

    private LocalGraphviz() {
    }

    /**
     * Returns the program {@code dot}, looked up once.
     *
     * @return the program; empty if Graphviz is not installed
     */
    static Optional<Path> dot() {
        final String set = System.getProperty(PROPERTY);
        if (set != null && !set.isBlank() && Files.isRegularFile(Path.of(set))) {
            return Optional.of(Path.of(set));
        }
        Optional<Path> dot = found;
        if (dot == null) {
            dot = find(System.getenv(), System.getProperty("os.name", ""));
            found = dot;
        }
        return dot;
    }

    /**
     * Looks for {@code dot} on the path of an environment and at the usual places.
     *
     * @param environment environment variables
     * @param os          name of the operating system as in {@code os.name}
     * @return the program; empty if there is none
     */
    static Optional<Path> find(final Map<String, String> environment, final String os) {
        final String name = os.toLowerCase(Locale.ROOT).startsWith("windows") ? "dot.exe" : "dot";
        final List<String> folders = new ArrayList<>();
        final String path = environment.getOrDefault("PATH", environment.getOrDefault("Path", ""));
        for (final String folder : path.split(File.pathSeparator)) {
            if (!folder.isBlank()) {
                folders.add(folder.strip());
            }
        }
        folders.addAll(USUAL_PLACES);
        for (final String folder : folders) {
            try {
                final Path candidate = Path.of(folder, name);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return Optional.of(candidate);
                }
            } catch (final RuntimeException e) {
                // a malformed entry of the path is skipped
            }
        }
        return Optional.empty();
    }

    /**
     * Tells whether a diagram is large enough that the installed Graphviz should lay it out.
     *
     * @param text the PlantUML text
     * @return {@code true} for a large diagram
     */
    static boolean large(final String text) {
        return text.length() >= LARGE_TEXT;
    }
}
