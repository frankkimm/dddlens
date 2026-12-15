package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings of this computer the launcher needs, with the same precedence as dddlens itself: the central folder
 * and the local Maven repository. Each comes from a system property, then an environment variable (only the central
 * folder has one), then {@code settings.yaml} in the central folder named by property, variable or default, then the
 * default. The file holds plain {@code key: "value"} lines, written by {@code dddlens config} or the web UI; a missing
 * or unreadable file and lines that do not parse are skipped.
 *
 * @param home            the central folder of dddlens; the class path cache lies below it
 * @param mavenRepository the local Maven repository, or {@code null} for the one of the Maven settings
 */
public record MachineSettings(Path home, Path mavenRepository) {

    /** System property of the central folder. */
    public static final String HOME_PROPERTY = "dddlens.home";

    /** Environment variable of the central folder. */
    public static final String HOME_VARIABLE = "DDDLENS_HOME";

    /** System property of Maven with the local repository. */
    public static final String MAVEN_PROPERTY = "maven.repo.local";

    private static final String HOME_KEY = "home";

    private static final String MAVEN_KEY = "mavenRepository";

    /**
     * The settings of the running process.
     *
     * @return the settings
     */
    public static MachineSettings current() {
        final Map<String, String> properties = new HashMap<>();
        for (final String name : List.of(HOME_PROPERTY, MAVEN_PROPERTY)) {
            final String value = System.getProperty(name);
            if (value != null) {
                properties.put(name, value);
            }
        }
        return of(properties, System.getenv(), System.getProperty("user.home", ""));
    }

    /**
     * The settings for given values.
     *
     * @param properties  system properties, of which {@value #HOME_PROPERTY} and {@value #MAVEN_PROPERTY} count
     * @param environment environment variables, of which {@value #HOME_VARIABLE} counts
     * @param userHome    folder of the user
     * @return the settings
     */
    public static MachineSettings of(final Map<String, String> properties, final Map<String, String> environment,
            final String userHome) {
        final String property = blankToNull(properties.get(HOME_PROPERTY));
        final String variable = blankToNull(environment.get(HOME_VARIABLE));
        final Path started = property != null ? Path.of(property) : variable != null ? Path.of(variable)
            : Path.of(userHome, ".dddlens");
        final Map<String, String> file = read(started.resolve("settings.yaml"));
        final String setHome = blankToNull(file.get(HOME_KEY));
        final Path home = property != null || variable != null || setHome == null ? started : Path.of(setHome);
        final String maven = blankToNull(properties.get(MAVEN_PROPERTY));
        final String setMaven = blankToNull(file.get(MAVEN_KEY));
        final Path repository = maven != null ? Path.of(maven) : setMaven != null ? Path.of(setMaven) : null;
        return new MachineSettings(home.toAbsolutePath().normalize(),
            repository == null ? null : repository.toAbsolutePath().normalize());
    }

    /**
     * Reads the keys of the launcher from a settings file.
     *
     * @param file the file
     * @return the values by key; empty if the file is missing or unreadable
     */
    static Map<String, String> read(final Path file) {
        final Map<String, String> values = new HashMap<>();
        if (!Files.isRegularFile(file)) {
            return values;
        }
        try {
            for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                final String trimmed = line.strip();
                for (final String key : List.of(HOME_KEY, MAVEN_KEY)) {
                    if (trimmed.startsWith(key + ":")) {
                        values.put(key, unquote(trimmed.substring(key.length() + 1).strip()));
                    }
                }
            }
        } catch (final IOException | RuntimeException e) {
            // an unreadable file counts as missing: the next level of the precedence applies
            values.clear();
        }
        return values;
    }

    private static String unquote(final String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return value;
    }

    private static String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
