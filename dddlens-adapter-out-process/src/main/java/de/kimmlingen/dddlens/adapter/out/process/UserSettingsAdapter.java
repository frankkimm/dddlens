package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineSettingsPort;
import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the settings of dddlens for this computer in {@code .dddlens/settings.yaml} in the folder of the user, a file
 * of plain {@code key: "value"} lines, and applies them as system properties: the renderer of PlantUML reads
 * {@value #GRAPHVIZ_PROPERTY} and the job of a renderer process carries it along.
 */
public class UserSettingsAdapter implements MachineSettingsPort {

    /** System property with the path of the Graphviz program {@code dot}. */
    public static final String GRAPHVIZ_PROPERTY = "dddlens.graphviz.dot";

    private static final String GRAPHVIZ_KEY = "graphvizDot";

    private static final String INTELLIJ_KEY = "intellij";

    private static final String VSCODE_KEY = "vscode";

    private static final String MAVEN_KEY = "mavenRepository";

    private static final String HOME_KEY = "home";

    /** System property of Maven with the local repository; a value given at the start goes before the setting. */
    static final String MAVEN_PROPERTY = "maven.repo.local";

    /** The settings file, fixed at the start before the setting of the central folder applies. */
    static final Path STARTED = DddlensHome.current().settings();

    /** Whether the start named the local repository itself, so that the setting leaves it. */
    private static final boolean MAVEN_GIVEN = System.getProperty(MAVEN_PROPERTY) != null;

    private static final List<String> USUAL_PLACES = List.of(
        "C:\\Program Files\\Graphviz\\bin", "C:\\Program Files (x86)\\Graphviz\\bin",
        "/opt/homebrew/bin", "/usr/local/bin", "/usr/bin");

    private final Path file;

    private final Map<String, String> environment;

    private final String os;

    /**
     * Creates the adapter for the user of the running process and applies the settings found.
     */
    public UserSettingsAdapter() {
        this(STARTED, System.getenv(),
            System.getProperty("os.name", ""));
        apply(read());
    }

    /**
     * Creates the adapter for a given file and system, for tests; nothing is applied.
     *
     * @param file        the settings file
     * @param environment environment variables
     * @param os          name of the operating system as in {@code os.name}
     */
    UserSettingsAdapter(final Path file, final Map<String, String> environment, final String os) {
        this.file = file;
        this.environment = Map.copyOf(environment);
        this.os = os.toLowerCase(Locale.ROOT);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public MachineSettings read() {
        if (!Files.isRegularFile(file)) {
            return MachineSettings.NONE;
        }
        try {
            final Map<String, String> values = new HashMap<>();
            for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                final String trimmed = line.strip();
                for (final String key : List.of(GRAPHVIZ_KEY, INTELLIJ_KEY, VSCODE_KEY, MAVEN_KEY, HOME_KEY)) {
                    if (trimmed.startsWith(key + ":")) {
                        values.put(key, unquote(trimmed.substring(key.length() + 1).strip()));
                    }
                }
            }
            return new MachineSettings(values.get(GRAPHVIZ_KEY), values.get(INTELLIJ_KEY), values.get(VSCODE_KEY),
                values.get(MAVEN_KEY), values.get(HOME_KEY));
        } catch (final IOException e) {
            return MachineSettings.NONE;
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void write(final MachineSettings settings) {
        final List<String> lines = new ArrayList<>(List.of("# Settings of dddlens for this computer, written by the web UI"));
        line(lines, GRAPHVIZ_KEY, settings.graphvizDot());
        line(lines, INTELLIJ_KEY, settings.intellij());
        line(lines, VSCODE_KEY, settings.vscode());
        line(lines, MAVEN_KEY, settings.mavenRepository());
        line(lines, HOME_KEY, settings.home());
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot write " + file + ": " + e.getMessage(),
                e);
        }
        apply(settings);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Path> graphvizDot() {
        final String set = System.getProperty(GRAPHVIZ_PROPERTY);
        if (set != null && !set.isBlank() && Files.isRegularFile(Path.of(set))) {
            return Optional.of(Path.of(set));
        }
        return find(environment, os);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Path> program(final Ide ide) {
        final String set = read().program(ide);
        if (set != null && Files.isRegularFile(Path.of(set))) {
            return Optional.of(Path.of(set));
        }
        return find(ide, environment, os);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Path location() {
        return file;
    }

    /**
     * Looks for {@code dot} on the path of an environment and at the places installers put it.
     *
     * @param environment environment variables
     * @param os          name of the operating system, lower case
     * @return the program; empty if there is none
     */
    static Optional<Path> find(final Map<String, String> environment, final String os) {
        final String name = os.startsWith("windows") ? "dot.exe" : "dot";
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
                if (Files.isRegularFile(candidate)) {
                    return Optional.of(candidate);
                }
            } catch (final RuntimeException e) {
                // a malformed entry of the path is skipped
            }
        }
        return Optional.empty();
    }

    private static void apply(final MachineSettings settings) {
        if (settings.graphvizDot() == null) {
            System.clearProperty(GRAPHVIZ_PROPERTY);
        } else {
            System.setProperty(GRAPHVIZ_PROPERTY, settings.graphvizDot());
        }
        if (!MAVEN_GIVEN) {
            if (settings.mavenRepository() == null) {
                System.clearProperty(MAVEN_PROPERTY);
            } else {
                System.setProperty(MAVEN_PROPERTY, settings.mavenRepository());
            }
        }
    }

    /**
     * Prepares the process at its start, before anything is fetched or cached: the central folder of the settings
     * (unless the start or the environment names one), the local Maven repository, and the places where the native
     * part of helm-java and GraalJS unpack what they need, below {@code cache/} instead of a new temporary folder per
     * start; leftovers of processes that ended abruptly are removed from the folder for temporary files. Values the
     * start gives as system properties stay.
     */
    public static void applyAtStart() {
        final UserSettingsAdapter adapter = new UserSettingsAdapter();
        final MachineSettings settings = adapter.read();
        if (settings.home() != null && System.getProperty(DddlensHome.PROPERTY) == null
            && System.getenv(DddlensHome.VARIABLE) == null) {
            System.setProperty(DddlensHome.PROPERTY, settings.home());
        }
        final DddlensHome home = DddlensHome.current();
        setIfAbsent("jna.tmpdir", home.cache("native").toString());
        setIfAbsent("polyglot.engine.userResourceCache", home.cache("graaljs").toString());
        final Path temp = Path.of(System.getProperty("java.io.tmpdir"));
        try {
            Files.createDirectories(temp);
        } catch (final IOException e) {
            // the folder of the start stays; writing to it fails later with its own message
        }
        TemporaryLeftovers.clean(temp, Instant.now(), temp.toAbsolutePath().normalize().startsWith(home.root())
            ? Duration.ZERO : TemporaryLeftovers.AGE);
    }

    private static void setIfAbsent(final String property, final String folder) {
        if (System.getProperty(property) == null) {
            try {
                Files.createDirectories(Path.of(folder));
                System.setProperty(property, folder);
            } catch (final IOException e) {
                // without the folder the library keeps its own temporary one
            }
        }
    }

    private static void line(final List<String> lines, final String key, final String value) {
        if (value != null) {
            lines.add(key + ": \"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
        }
    }

    /**
     * Looks for the program of a development environment on the path of an environment and at the places its
     * installers put it: the scripts of the JetBrains Toolbox, the folders of IntelliJ IDEA and VS Code.
     *
     * @param ide         the environment
     * @param environment environment variables
     * @param os          name of the operating system, lower case
     * @return the program; empty if there is none
     */
    static Optional<Path> find(final Ide ide, final Map<String, String> environment, final String os) {
        final boolean windows = os.startsWith("windows");
        final boolean mac = os.startsWith("mac");
        final List<String> names = switch (ide) {
            case INTELLIJ -> windows ? List.of("idea64.exe", "idea.cmd", "idea.bat", "idea.exe")
                : List.of("idea", "idea.sh");
            case VSCODE -> windows ? List.of("code.cmd") : List.of("code");
        };
        final List<Path> folders = new ArrayList<>(pathFolders(environment));
        final String home = environment.getOrDefault("USERPROFILE", environment.getOrDefault("HOME",
            System.getProperty("user.home", "")));
        final String local = environment.getOrDefault("LOCALAPPDATA", Path.of(home, "AppData", "Local").toString());
        switch (ide) {
            case INTELLIJ -> {
                if (windows) {
                    folders.add(Path.of(local, "JetBrains", "Toolbox", "scripts"));
                    folders.addAll(installed(Path.of(local, "Programs"), "IntelliJ IDEA", "bin"));
                    folders.addAll(installed(Path.of("C:\\Program Files\\JetBrains"), "IntelliJ IDEA", "bin"));
                } else if (mac) {
                    folders.add(Path.of(home, "Library", "Application Support", "JetBrains", "Toolbox", "scripts"));
                    folders.add(Path.of("/Applications/IntelliJ IDEA.app/Contents/MacOS"));
                    folders.add(Path.of("/Applications/IntelliJ IDEA CE.app/Contents/MacOS"));
                } else {
                    folders.add(Path.of(home, ".local", "share", "JetBrains", "Toolbox", "scripts"));
                    folders.add(Path.of("/snap/bin"));
                    folders.addAll(installed(Path.of("/opt"), "idea", "bin"));
                }
            }
            case VSCODE -> {
                if (windows) {
                    folders.add(Path.of(local, "Programs", "Microsoft VS Code", "bin"));
                    folders.add(Path.of("C:\\Program Files\\Microsoft VS Code\\bin"));
                } else if (mac) {
                    folders.add(Path.of("/Applications/Visual Studio Code.app/Contents/Resources/app/bin"));
                    folders.add(Path.of("/usr/local/bin"));
                } else {
                    folders.add(Path.of("/usr/bin"));
                    folders.add(Path.of("/snap/bin"));
                }
            }
            default -> {
            }
        }
        for (final Path folder : folders) {
            for (final String name : names) {
                try {
                    final Path candidate = folder.resolve(name);
                    if (Files.isRegularFile(candidate)) {
                        return Optional.of(candidate);
                    }
                } catch (final RuntimeException e) {
                    // a malformed entry of the path is skipped
                }
            }
        }
        return Optional.empty();
    }

    private static List<Path> pathFolders(final Map<String, String> environment) {
        final List<Path> folders = new ArrayList<>();
        final String path = environment.getOrDefault("PATH", environment.getOrDefault("Path", ""));
        for (final String folder : path.split(File.pathSeparator)) {
            if (!folder.isBlank()) {
                try {
                    folders.add(Path.of(folder.strip()));
                } catch (final RuntimeException e) {
                    // a malformed entry of the path is skipped
                }
            }
        }
        return folders;
    }

    /** The given folder of each installation below a parent whose name begins with a prefix, newest name first. */
    private static List<Path> installed(final Path parent, final String prefix, final String folder) {
        final List<Path> found = new ArrayList<>();
        if (!Files.isDirectory(parent)) {
            return found;
        }
        try (DirectoryStream<Path> children = Files.newDirectoryStream(parent, prefix + "*")) {
            children.forEach(child -> found.add(child.resolve(folder)));
        } catch (final IOException | RuntimeException e) {
            return found;
        }
        found.sort(Comparator.comparing(Path::toString).reversed());
        return found;
    }

    private static String unquote(final String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return value;
    }
}
