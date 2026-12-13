package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineFolderPort;
import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The central folder of dddlens in the file system: sums and empties {@code cache/} and writes the start scripts into
 * {@code bin/}. The program a script starts is the archive the running process was started from with {@code -jar}: the
 * command line ({@code dddlens-cli*.jar}) or the web UI ({@code dddlens-ui*.jar}).
 */
public class MachineFolderAdapter implements MachineFolderPort {

    /** JVM options of the scripts, as in the scripts of the distribution: GraalJS loads native code. */
    private static final String OPTIONS = "--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow";

    private final DddlensHome home;

    private final String origin;

    private final String command;

    private final Map<String, String> environment;

    private final boolean windows;

    /**
     * Creates the adapter for the running process.
     */
    public MachineFolderAdapter() {
        this(DddlensHome.current(), origin(System.getProperty(DddlensHome.PROPERTY), System.getenv(),
            new UserSettingsAdapter(UserSettingsAdapter.STARTED, Map.of(), "").read().home()),
            System.getProperty("sun.java.command", ""), System.getenv(),
            System.getProperty("os.name", ""));
    }

    /**
     * Creates the adapter for given values, for tests.
     *
     * @param home        the central folder
     * @param origin      what named it
     * @param command     the command line of the process, first the archive started with {@code -jar}
     * @param environment environment variables
     * @param os          name of the operating system as in {@code os.name}
     */
    MachineFolderAdapter(final DddlensHome home, final String origin, final String command,
            final Map<String, String> environment, final String os) {
        this.home = home;
        this.origin = origin;
        this.command = command == null ? "" : command;
        this.environment = Map.copyOf(environment);
        this.windows = os.toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * Names what set the central folder.
     *
     * @param property    value of the system property or {@code null}
     * @param environment environment variables
     * @param settings    the folder of the settings or {@code null}
     * @return {@code property}, {@code settings}, {@code environment} or {@code default}
     */
    static String origin(final String property, final Map<String, String> environment, final String settings) {
        final String variable = environment.get(DddlensHome.VARIABLE);
        if (property != null && !property.isBlank()) {
            return property.equals(settings) && (variable == null || variable.isBlank()) ? "settings" : "property";
        }
        return variable != null && !variable.isBlank() ? "environment" : "default";
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public MachineFolder describe() {
        return new MachineFolder(home.root(), origin, home.cache(), size(home.cache()), mavenRepository(
            System.getProperty(UserSettingsAdapter.MAVEN_PROPERTY), System.getProperty("user.home", "")),
            scripts(List.of()));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public MachineFolder clearCache() {
        final Path cache = home.cache();
        if (Files.isDirectory(cache)) {
            try (Stream<Path> files = Files.walk(cache)) {
                for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    if (!file.equals(cache)) {
                        Files.deleteIfExists(file);
                    }
                }
            } catch (final IOException | UncheckedIOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot empty " + cache + ": "
                    + e.getMessage(), e);
            }
        }
        return describe();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public StartScripts installStartScripts() {
        final Path archive = archive(command);
        final List<Path> written = new ArrayList<>();
        if (archive != null) {
            final String name = archive.getFileName().toString().startsWith("dddlens-ui") ? "dddlens-ui" : "dddlens";
            try {
                Files.createDirectories(home.bin());
                final Path shell = home.bin().resolve(name);
                Files.writeString(shell, shell(archive, name), StandardCharsets.UTF_8);
                shell.toFile().setExecutable(true, false);
                written.add(shell);
                final Path batch = home.bin().resolve(name + ".cmd");
                Files.writeString(batch, batch(archive, name), StandardCharsets.UTF_8);
                written.add(batch);
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot write the start scripts to "
                    + home.bin() + ": " + e.getMessage(), e);
            }
        }
        return scripts(written);
    }

    /**
     * The archive a command line starts with {@code -jar}, if it is one of dddlens.
     *
     * @param command the command line of the process
     * @return the archive, absolute; {@code null} for another start, e.g. from the classes of a build
     */
    static Path archive(final String command) {
        final String first = command.strip().split("\\s+", 2)[0];
        if (!first.endsWith(".jar")) {
            return null;
        }
        final String name = Path.of(first).getFileName().toString();
        return name.startsWith("dddlens-cli") || name.startsWith("dddlens-ui")
            ? Path.of(first).toAbsolutePath().normalize() : null;
    }

    /**
     * The local Maven repository artifacts are resolved in: the one the system property names, else the default of
     * Maven. A repository named in the settings of Maven is not read here.
     *
     * @param property value of {@code maven.repo.local} or {@code null}
     * @param userHome folder of the user
     * @return the folder
     */
    static Path mavenRepository(final String property, final String userHome) {
        return property != null && !property.isBlank() ? Path.of(property.strip()).toAbsolutePath().normalize()
            : Path.of(userHome, ".m2", "repository");
    }

    private StartScripts scripts(final List<Path> written) {
        final Path bin = home.bin();
        final String path = environment.getOrDefault("PATH", environment.getOrDefault("Path", ""));
        boolean onPath = false;
        for (final String folder : path.split(File.pathSeparator)) {
            try {
                onPath |= !folder.isBlank() && Path.of(folder.strip()).toAbsolutePath().normalize().equals(bin);
            } catch (final RuntimeException e) {
                // a malformed entry of the path is skipped
            }
        }
        final String hint = windows ? "setx PATH \"%PATH%;" + bin + "\""
            : "export PATH=\"" + bin + ":$PATH\"   # e.g. in ~/.profile";
        return new StartScripts(bin, written, hint, onPath);
    }

    private static String shell(final Path archive, final String name) {
        return "#!/bin/sh\n"
            + "# Starts " + name + ", written by dddlens into the central folder. Further JVM options in DDDLENS_OPTS.\n"
            + "if [ -n \"$JAVA_HOME\" ]; then\n    JAVA=\"$JAVA_HOME/bin/java\"\nelse\n    JAVA=java\nfi\n"
            + "# shellcheck disable=SC2086\n"
            + "exec \"$JAVA\" " + OPTIONS + " $DDDLENS_OPTS -jar \"" + archive.toString().replace('\\', '/') + "\" \"$@\"\n";
    }

    private static String batch(final Path archive, final String name) {
        return "@echo off\r\n"
            + "rem Starts " + name + ", written by dddlens into the central folder. Further JVM options in DDDLENS_OPTS.\r\n"
            + "setlocal\r\n"
            + "if defined JAVA_HOME (set \"JAVA=%JAVA_HOME%\\bin\\java\") else (set \"JAVA=java\")\r\n"
            + "\"%JAVA%\" " + OPTIONS + " %DDDLENS_OPTS% -jar \"" + archive + "\" %*\r\n"
            + "exit /b %ERRORLEVEL%\r\n";
    }

    private static long size(final Path folder) {
        if (!Files.isDirectory(folder)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).mapToLong(file -> {
                try {
                    return Files.size(file);
                } catch (final IOException e) {
                    return 0;
                }
            }).sum();
        } catch (final IOException | UncheckedIOException e) {
            return 0;
        }
    }
}
