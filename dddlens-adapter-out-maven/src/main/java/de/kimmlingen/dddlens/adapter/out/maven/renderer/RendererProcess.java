package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * A renderer in a JVM of its own, with the renderer and its libraries on the class path; texts and images go through
 * files. The build that runs dddlens sees neither the libraries nor the warnings of their runtimes. The JVM is started
 * with the first job and kept for the following jobs with the same class path, so that a run starts it once per
 * renderer and the runtimes stay warm; it ends with the JVM of dddlens, or when a job exceeds its time limit or the
 * renderer fails, and the next job starts a new one.
 */
final class RendererProcess implements ImageRenderPort {

    /** Options of the JVM: the JavaScript and WebAssembly runtimes need these on recent JDKs. */
    static final List<String> OPTIONS = List.of("--sun-misc-unsafe-memory-access=allow",
        "--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=true");

    /** Time the JVM may need to start the runtimes, in addition to the time limits of the diagrams. */
    private static final long START_SECONDS = 120;

    /** Running renderers by their class path. */
    private static final Map<List<Path>, Server> SERVERS = new ConcurrentHashMap<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> SERVERS.values().forEach(Server::stop),
            "dddlens-renderer-stop"));
    }

    private final String name;

    private final ImageSource source;

    private final List<Path> classpath;

    /**
     * Creates the renderer.
     *
     * @param name      name of the renderer
     * @param source    text form it renders
     * @param libraries the renderer artifact and its libraries
     */
    RendererProcess(final String name, final ImageSource source, final List<Path> libraries) {
        this.name = Objects.requireNonNull(name, "name");
        this.source = Objects.requireNonNull(source, "source");
        final Set<Path> entries = new LinkedHashSet<>(libraries);
        // The renderer sees the types of its port and the entry of the JVM, but nothing else of dddlens.
        entries.add(location(ImageRenderPort.class));
        entries.add(location(ImageSettings.class));
        entries.add(location(RendererMain.class));
        this.classpath = List.copyOf(entries);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return name;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageSource source() {
        return source;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
        Path folder = null;
        try {
            folder = Files.createTempDirectory("dddlens-renderer-");
            final RendererJob job = new RendererJob(name, requests, settings);
            job.write(folder);
            final long limit = settings.timeout().toSeconds() * Math.max(1, requests.size()) + START_SECONDS;
            final Server server = SERVERS.compute(classpath, (key, running) -> running != null && running.alive()
                ? running : Server.start(key));
            final Optional<String> answer = server.run(folder, limit);
            if (answer.isEmpty()) {
                SERVERS.remove(classpath, server);
                server.stop();
                return job.readResults(folder, "time limit of the renderer exceeded");
            }
            if (!RendererMain.DONE.equals(answer.get())) {
                SERVERS.remove(classpath, server);
                final String tail = server.tail();
                server.stop();
                throw new IllegalStateException(("the renderer " + name + " failed: " + answer.get()
                    .replaceFirst("^" + RendererMain.FAILED + " ?", "") + " " + tail).strip());
            }
            return job.readResults(folder, "no image");
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        } finally {
            delete(folder);
        }
    }

    private static Path location(final Class<?> type) {
        try {
            return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException("cannot locate " + type, e);
        }
    }

    private static void delete(final Path folder) {
        if (folder == null) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        } catch (final IOException e) {
            // a temporary folder left behind does no harm
        }
    }

    /**
     * A running renderer JVM: jobs go in on its standard input, answers come back on its standard output, its other
     * output goes to a log.
     */
    private static final class Server {

        private final Process process;

        private final BufferedWriter jobs;

        private final BlockingQueue<String> answers = new LinkedBlockingQueue<>();

        private final Path log;

        private Server(final Process process, final Path log) {
            this.process = process;
            this.log = log;
            this.jobs = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            final Thread reader = new Thread(() -> {
                try (BufferedReader lines = new BufferedReader(new InputStreamReader(process.getInputStream(),
                    StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = lines.readLine()) != null) {
                        // the JVM itself may write to the standard output, e.g. messages of its options
                        if (line.equals(RendererMain.DONE) || line.startsWith(RendererMain.FAILED)) {
                            answers.add(line);
                        }
                    }
                } catch (final IOException e) {
                    // the process ended; a waiting job notices it
                }
                answers.add(RendererMain.FAILED + " the renderer ended");
            }, "dddlens-renderer-answers");
            reader.setDaemon(true);
            reader.start();
        }

        static Server start(final List<Path> classpath) {
            try {
                final Path log = Files.createTempFile("dddlens-renderer-", ".log");
                log.toFile().deleteOnExit();
                final List<String> command = new ArrayList<>();
                command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
                command.addAll(OPTIONS);
                command.add("-cp");
                command.add(String.join(File.pathSeparator, classpath.stream().map(Path::toString).toList()));
                command.add(RendererMain.class.getName());
                command.add(RendererMain.SERVE);
                final Process process = new ProcessBuilder(command).redirectError(log.toFile()).start();
                return new Server(process, log);
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        boolean alive() {
            return process.isAlive();
        }

        /**
         * Runs a job and waits for its answer.
         *
         * @return the answer; empty if the time limit passed
         */
        synchronized Optional<String> run(final Path folder, final long seconds) throws IOException,
                InterruptedException {
            answers.clear();
            jobs.write(folder.toString());
            jobs.newLine();
            jobs.flush();
            return Optional.ofNullable(answers.poll(seconds, TimeUnit.SECONDS));
        }

        String tail() {
            try {
                final List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
                return String.join(" ", lines.subList(Math.max(0, lines.size() - 5), lines.size())).strip();
            } catch (final IOException e) {
                return "";
            }
        }

        void stop() {
            process.destroyForcibly();
            try {
                process.waitFor(5, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            try {
                Files.deleteIfExists(log);
            } catch (final IOException e) {
                // a log left behind does no harm
            }
        }
    }
}
