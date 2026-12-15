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
 * {@code bin/}. The scripts {@code dddlens} and {@code dddlens.cmd} start the start artifact the running process was
 * started from ({@code java -jar dddlens-<version>.jar}, which names itself in the system property
 * {@value #LAUNCHER_PROPERTY}): {@code dddlens <command>} the command line, {@code dddlens ui} the web UI. A start
 * from the offline archive passes its bundled repository ({@value #BUNDLED_PROPERTY}) on to the scripts. The scripts
 * {@code dddlens-ui} and {@code dddlens-ui.cmd} earlier versions wrote are removed when dddlens wrote them.
 */
public class MachineFolderAdapter implements MachineFolderPort {

    /** System property in which the start artifact names its jar. */
    static final String LAUNCHER_PROPERTY = "dddlens.launcher.jar";

    /** System property with the bundled repository of the offline archive or the image. */
    static final String BUNDLED_PROPERTY = "dddlens.repository.bundled";

    /** JVM options of the scripts, as in the scripts of the offline archive: GraalJS loads native code. */
    private static final String OPTIONS = "--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow";

    /** Name of the scripts. */
    private static final String NAME = "dddlens";

    /** Start scripts of the web UI earlier versions wrote into {@code bin/}. */
    private static final List<String> EARLIER_SCRIPTS = List.of("dddlens-ui", "dddlens-ui.cmd");

    /** What the first lines of a start script dddlens wrote say, in lower case. */
    private static final String MARK = "written by dddlens";

    /** How many lines at the top of a script are searched for the mark. */
    private static final int HEADER_LINES = 3;

    private final DddlensHome home;

    private final String origin;

    private final Path launcher;

    private final Path bundled;

    private final Map<String, String> environment;

    private final boolean windows;

    /**
     * Creates the adapter for the running process.
     */
    public MachineFolderAdapter() {
        this(DddlensHome.current(), origin(System.getProperty(DddlensHome.PROPERTY), System.getenv(),
            new UserSettingsAdapter(UserSettingsAdapter.STARTED, Map.of(), "").read().home()),
            path(System.getProperty(LAUNCHER_PROPERTY)), path(System.getProperty(BUNDLED_PROPERTY)), System.getenv(),
            System.getProperty("os.name", ""));
    }

    /**
     * Creates the adapter for given values, for tests.
     *
     * @param home        the central folder
     * @param origin      what named it
     * @param launcher    the start artifact the process was started from, or {@code null}
     * @param bundled     the bundled repository of the start, or {@code null}
     * @param environment environment variables
     * @param os          name of the operating system as in {@code os.name}
     */
    MachineFolderAdapter(final DddlensHome home, final String origin, final Path launcher, final Path bundled,
            final Map<String, String> environment, final String os) {
        this.home = home;
        this.origin = origin;
        this.launcher = launcher;
        this.bundled = bundled;
        this.environment = Map.copyOf(environment);
        this.windows = os.toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * A path from a system property.
     *
     * @param value the value, or {@code null}
     * @return the absolute path; {@code null} for a missing or blank value
     */
    static Path path(final String value) {
        return value == null || value.isBlank() ? null : Path.of(value.strip()).toAbsolutePath().normalize();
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
            scripts(List.of(), List.of()));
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
        final List<Path> written = new ArrayList<>();
        final List<Path> removed = new ArrayList<>();
        if (launcher != null) {
            try {
                Files.createDirectories(home.bin());
                final Path shell = home.bin().resolve(NAME);
                Files.writeString(shell, shell(launcher, bundled), StandardCharsets.UTF_8);
                shell.toFile().setExecutable(true, false);
                written.add(shell);
                final Path batch = home.bin().resolve(NAME + ".cmd");
                Files.writeString(batch, batch(launcher, bundled), StandardCharsets.UTF_8);
                written.add(batch);
                removed.addAll(removeEarlierScripts(home.bin()));
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot write the start scripts to "
                    + home.bin() + ": " + e.getMessage(), e);
            }
        }
        return scripts(written, removed);
    }

    /**
     * Removes the start scripts of the web UI that earlier versions wrote; {@code dddlens ui} replaces them. A file of
     * that name that dddlens did not write, recognised by the missing mark in its first lines, stays.
     *
     * @param bin the folder of the start scripts
     * @return the scripts removed
     * @throws IOException if a script cannot be read or removed
     */
    static List<Path> removeEarlierScripts(final Path bin) throws IOException {
        final List<Path> removed = new ArrayList<>();
        for (final String name : EARLIER_SCRIPTS) {
            final Path script = bin.resolve(name);
            if (Files.isRegularFile(script) && writtenByDddlens(script)) {
                Files.delete(script);
                removed.add(script);
            }
        }
        return removed;
    }

    private static boolean writtenByDddlens(final Path script) throws IOException {
        try (Stream<String> lines = Files.lines(script, StandardCharsets.UTF_8)) {
            return lines.limit(HEADER_LINES).anyMatch(line -> line.toLowerCase(Locale.ROOT).contains(MARK));
        } catch (final UncheckedIOException e) {
            // a file that is no text of UTF-8 is none of the scripts
            return false;
        }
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

    private StartScripts scripts(final List<Path> written, final List<Path> removed) {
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
        return new StartScripts(bin, written, removed, hint, onPath);
    }

    private static String shell(final Path launcher, final Path bundled) {
        final String repository = bundled == null ? ""
            : " \"-D" + BUNDLED_PROPERTY + "=" + bundled.toString().replace('\\', '/') + "\"";
        return "#!/bin/sh\n"
            + "# Starts dddlens: dddlens <command> the command line, dddlens ui the web UI.\n"
            + "# Written by dddlens into the central folder. Further JVM options in DDDLENS_OPTS.\n"
            + "if [ -n \"$JAVA_HOME\" ]; then\n    JAVA=\"$JAVA_HOME/bin/java\"\nelse\n    JAVA=java\nfi\n"
            + "# shellcheck disable=SC2086\n"
            + "exec \"$JAVA\" " + OPTIONS + repository + " $DDDLENS_OPTS -jar \""
            + launcher.toString().replace('\\', '/') + "\" \"$@\"\n";
    }

    private static String batch(final Path launcher, final Path bundled) {
        final String repository = bundled == null ? "" : " \"-D" + BUNDLED_PROPERTY + "=" + bundled + "\"";
        return "@echo off\r\n"
            + "rem Starts dddlens: dddlens <command> the command line, dddlens ui the web UI.\r\n"
            + "rem Written by dddlens into the central folder. Further JVM options in DDDLENS_OPTS.\r\n"
            + "setlocal\r\n"
            + "if defined JAVA_HOME (set \"JAVA=%JAVA_HOME%\\bin\\java\") else (set \"JAVA=java\")\r\n"
            + "\"%JAVA%\" " + OPTIONS + repository + " %DDDLENS_OPTS% -jar \"" + launcher + "\" %*\r\n"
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
