package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * The start artifact of dddlens: {@code java -jar dddlens-<version>.jar <command> [arguments]}. The first argument
 * {@code ui} starts the web UI with the arguments after it; every other first argument goes with all arguments to the
 * command line ({@code run}, {@code diff}, {@code analyze}, {@code clean}, {@code config}, {@code install},
 * {@code --help}, {@code --version}), whose parser reports an unknown command. Without arguments the launcher shows
 * the commands and ends with exit code 2.
 *
 * <p>
 * The libraries of the version come through Maven with the settings of the user ({@code settings.xml}: mirrors,
 * proxies, servers) into the local Maven repository of this computer; the launcher remembers the class path per
 * version and mode in the central folder ({@link ClasspathCache}) and checks before each start that every jar of it is
 * there. A missing jar is resolved once more; without a repository the start ends with exit code 1 and names the
 * offline archive. A {@code -SNAPSHOT} version is resolved at every start.
 * </p>
 *
 * <p>
 * System properties: {@code dddlens.home} and {@code maven.repo.local} as in dddlens ({@link MachineSettings}),
 * {@code maven.settings} for another settings file of Maven, {@code dddlens.repository.bundled} for a bundled,
 * read-only repository (set by {@code bin/dddlens} of the offline archive and of the image). The launcher hands its
 * own path to dddlens as {@code dddlens.launcher.jar}, from which {@code dddlens install} writes start scripts.
 * {@code --prepare} resolves both modes, remembers them and starts nothing; the image checks its repository with it.
 * </p>
 */
public final class Launcher {

    /** The group of the modules of dddlens. */
    public static final String GROUP = "de.kimmlingen.dddlens";

    /** System property with the path of this jar, for the start scripts of {@code dddlens install}. */
    public static final String JAR_PROPERTY = "dddlens.launcher.jar";

    /** System property with a bundled, read-only Maven repository. */
    public static final String BUNDLED_PROPERTY = "dddlens.repository.bundled";

    /** System property with another settings file of Maven. */
    public static final String SETTINGS_PROPERTY = "maven.settings";

    /** The option that resolves and remembers both modes without starting one. */
    public static final String PREPARE = "--prepare";

    private final String version;

    private final ClasspathCache cache;

    private final Resolution resolution;

    private final Starter starter;

    private final Path jar;

    private final PrintStream out;

    private final PrintStream err;

    /**
     * Creates a launcher.
     *
     * @param version    the version of dddlens to start
     * @param settings   the settings of this computer
     * @param resolution the resolution of the libraries
     * @param starter    starts the main class
     * @param jar        the jar of the launcher, or {@code null} if it does not run from one
     * @param out        standard output
     * @param err        error output
     */
    public Launcher(final String version, final MachineSettings settings, final Resolution resolution,
            final Starter starter, final Path jar, final PrintStream out, final PrintStream err) {
        this.version = version;
        this.cache = new ClasspathCache(settings.home(), version);
        this.resolution = resolution;
        this.starter = starter;
        this.jar = jar;
        this.out = out;
        this.err = err;
    }

    /**
     * Starts dddlens; ends the process with the exit code of the launcher if it cannot start it.
     *
     * @param args the command and its arguments
     */
    public static void main(final String[] args) {
        final int code = current().run(args);
        if (code != 0) {
            System.exit(code);
        }
    }

    /**
     * The launcher of the running process, with the version it was built with.
     *
     * @return the launcher
     */
    static Launcher current() {
        final MachineSettings settings = MachineSettings.current();
        final Path bundled = path(System.getProperty(BUNDLED_PROPERTY));
        final Resolution resolution = new MavenResolution(settings.mavenRepository(),
            path(System.getProperty(SETTINGS_PROPERTY)), bundled, System.getProperty(MavenResolution.TAIL));
        return new Launcher(version(), settings, resolution, Starter.isolated(), ownJar(), System.out, System.err);
    }

    /**
     * Runs the launcher.
     *
     * @param args the command and its arguments
     * @return {@code 0} when dddlens started or {@code --prepare} succeeded, {@code 1} if the libraries cannot be
     *     loaded or dddlens failed to start, {@code 2} without arguments
     */
    public int run(final String[] args) {
        if (args.length == 0) {
            err.print(help());
            err.flush();
            return LauncherException.INVALID;
        }
        try {
            if (PREPARE.equals(args[0])) {
                for (final Mode mode : Mode.values()) {
                    final List<Path> jars = classpath(mode, true);
                    out.println(mode.key() + ": " + jars.size() + " libraries in " + cache.file(mode));
                }
                return 0;
            }
            final Mode mode = Mode.of(args[0]);
            final String[] rest = mode == Mode.UI ? Arrays.copyOfRange(args, 1, args.length) : args;
            final List<Path> jars = classpath(mode, false);
            if (jar != null) {
                System.setProperty(JAR_PROPERTY, jar.toString());
            }
            starter.start(mode.mainClass(), jars, rest);
            return 0;
        } catch (final LauncherException e) {
            err.println(e.getMessage());
            err.flush();
            return e.exitCode();
        } catch (final Exception e) {
            err.println("dddlens did not start: " + e);
            e.printStackTrace(err);
            err.flush();
            return LauncherException.FAILED;
        }
    }

    /**
     * The class path of a mode: the remembered one if all its jars are there, else resolved and remembered.
     *
     * @param mode    the mode
     * @param prepare whether to resolve anyway and remember also a {@code -SNAPSHOT} version
     * @return the jars
     * @throws LauncherException if the libraries cannot be resolved
     */
    List<Path> classpath(final Mode mode, final boolean prepare) throws LauncherException {
        final String coordinate = GROUP + ":" + mode.artifactId() + ":" + version;
        final boolean snapshot = version.endsWith("-SNAPSHOT");
        if (!prepare && !snapshot) {
            final Optional<List<Path>> remembered = cache.read(mode, resolution.origin());
            if (remembered.isPresent()) {
                final List<Path> missing = ClasspathCache.missing(remembered.get());
                if (missing.isEmpty()) {
                    return remembered.get();
                }
                try {
                    return resolveAndRemember(mode, coordinate);
                } catch (final LauncherException e) {
                    throw new LauncherException(LauncherException.FAILED, "dddlens misses " + missing.size()
                        + " of its libraries, e.g. " + missing.getFirst() + ", and cannot load them again:"
                        + System.lineSeparator() + e.getMessage() + System.lineSeparator() + offlineHint(), e);
                }
            }
        }
        if (snapshot && !prepare) {
            return resolve(coordinate);
        }
        return resolveAndRemember(mode, coordinate);
    }

    private List<Path> resolveAndRemember(final Mode mode, final String coordinate) throws LauncherException {
        final List<Path> jars = resolve(coordinate);
        try {
            cache.write(mode, resolution.origin(), jars);
        } catch (final IOException e) {
            // only the next start gets slower: it resolves again
            err.println("dddlens cannot remember its class path in " + cache.file(mode) + ": " + e.getMessage());
        }
        return jars;
    }

    private List<Path> resolve(final String coordinate) throws LauncherException {
        try {
            return resolution.resolve(coordinate);
        } catch (final LauncherException e) {
            throw new LauncherException(e.exitCode(), e.getMessage() + System.lineSeparator() + offlineHint(), e);
        }
    }

    private String offlineHint() {
        return "Without access to a Maven repository, start dddlens from the offline archive dddlens-" + version
            + "-full.zip of the release; its bin/dddlens needs no network.";
    }

    /**
     * The help shown without arguments.
     *
     * @return the commands of the launcher
     */
    String help() {
        final String n = System.lineSeparator();
        return "dddlens " + version + n
            + "Usage: java -jar dddlens-" + version + ".jar <command> [arguments]" + n
            + "Commands:" + n
            + "  ui        Starts the web UI: ui [<workspace file>] [--host <host>] [--port <port>] [--no-browser]" + n
            + "            [--run-only]" + n
            + "  run       Documents the applications of a workspace file." + n
            + "  diff      Compares two states of the architecture." + n
            + "  analyze   Proposes the configurations of the applications of a workspace file." + n
            + "  clean     Lists and removes the copies of states of the projects of a workspace." + n
            + "  config    Shows the effective configuration of the applications of a workspace file." + n
            + "  install   Writes the start scripts into bin/ of the central folder of dddlens." + n
            + "  --help    Help of the command line, <command> --help that of a command; --version its version." + n
            + "The first start loads the libraries through Maven (settings.xml: mirrors, proxies, servers)." + n;
    }

    private static String version() {
        try (InputStream in = Launcher.class.getResourceAsStream("launcher.properties")) {
            final Properties properties = new Properties();
            if (in != null) {
                properties.load(in);
            }
            return properties.getProperty("version", "unknown");
        } catch (final IOException e) {
            return "unknown";
        }
    }

    private static Path ownJar() {
        try {
            final Path location = Path.of(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return location.getFileName().toString().endsWith(".jar") ? location.toAbsolutePath() : null;
        } catch (final URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    private static Path path(final String value) {
        return value == null || value.isBlank() ? null : Path.of(value.strip()).toAbsolutePath().normalize();
    }
}
