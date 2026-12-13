package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.ConsoleHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * The log of the server: everything from INFO on goes to {@code logs/server.log} in the central folder of dddlens,
 * warnings and errors also to the terminal. Past {@value #LIMIT} bytes the file becomes {@code server.log.1}, the
 * older ones move on, and {@value #KEPT} of them stay.
 */
final class ServerLog {

    /** Size from which the log is renamed and begun anew. */
    static final long LIMIT = 5L * 1024 * 1024;

    /** Number of older logs kept. */
    static final int KEPT = 3;

    /** Number of lines the web UI shows from the end of the log. */
    static final int TAIL = 2_000;

    /** Loggers whose messages below a warning are of no interest, e.g. a warning for every type not found. */
    private static final List<String> QUIET = List.of("sootup", "org.eclipse.jetty", "io.javalin");

    /**
     * Loggers whose warnings are of no interest either: the Maven resolver creates every lock name mapper at its start,
     * among them one that asks for the name of the host and warns with a stack trace where it has none, e.g. in a
     * container without network, although dddlens never uses that mapper.
     */
    static final List<String> SILENT = List.of(
        "org.eclipse.aether.internal.impl.synccontext.named.DiscriminatingNameMapper");

    /** The configured loggers; the logging keeps loggers only weakly, and a collected one would lose its level. */
    private static final List<Logger> CONFIGURED = new ArrayList<>();

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private ServerLog() {
    }

    /** System property with another file for the log, e.g. for tests of the whole server. */
    static final String PROPERTY = "dddlens.log";

    /**
     * The log of the user running the server, or the file the system property {@value #PROPERTY} names.
     *
     * @return the file
     */
    static Path file() {
        final String set = System.getProperty(PROPERTY);
        return set != null && !set.isBlank() ? Path.of(set)
            : DddlensHome.current().logs().resolve("server.log");
    }

    /**
     * Sends the log of the process to the file and the terminal. A file that cannot be written leaves the terminal;
     * the reason is told there once.
     *
     * @param file the file of the log
     */
    static void install(final Path file) {
        LogManager.getLogManager().reset();
        final Logger root = Logger.getLogger("");
        root.setLevel(Level.INFO);
        final Formatter format = new LineFormat();
        final ConsoleHandler console = new ConsoleHandler();
        console.setLevel(Level.WARNING);
        console.setFormatter(format);
        root.addHandler(console);
        try {
            final RotatingFile handler = new RotatingFile(file, LIMIT, KEPT);
            handler.setLevel(Level.INFO);
            handler.setFormatter(format);
            root.addHandler(handler);
        } catch (final UncheckedIOException e) {
            System.err.println("dddlens ui: no log in " + file + ": " + e.getCause().getMessage());
        }
        quiet();
    }

    /**
     * Raises the level of the loggers in {@link #QUIET} to warnings and of those in {@link #SILENT} to errors.
     */
    static synchronized void quiet() {
        CONFIGURED.clear();
        for (final String quiet : QUIET) {
            final Logger logger = Logger.getLogger(quiet);
            logger.setLevel(Level.WARNING);
            CONFIGURED.add(logger);
        }
        for (final String silent : SILENT) {
            final Logger logger = Logger.getLogger(silent);
            logger.setLevel(Level.SEVERE);
            CONFIGURED.add(logger);
        }
    }

    /**
     * Reads the end of a log.
     *
     * @param file  the log
     * @param lines number of lines at most
     * @return the last lines; empty if there is no log
     */
    static List<String> tail(final Path file, final int lines) {
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            final List<String> all = Files.readAllLines(file, StandardCharsets.UTF_8);
            return new ArrayList<>(all.subList(Math.max(0, all.size() - lines), all.size()));
        } catch (final IOException | UncheckedIOException e) {
            return List.of("(" + file + " cannot be read: " + e.getMessage() + ")");
        }
    }

    /**
     * One line per message: time, level, logger, message, and the stack trace of a cause below it.
     */
    static final class LineFormat extends Formatter {

        @Override
        public String format(final LogRecord record) {
            final StringBuilder line = new StringBuilder();
            line.append(TIME.format(LocalDateTime.ofInstant(record.getInstant(), ZoneId.systemDefault())))
                .append(' ').append(String.format("%-7s", record.getLevel().getName()))
                .append(' ').append(shortName(record.getLoggerName()))
                .append(" - ").append(formatMessage(record)).append(System.lineSeparator());
            if (record.getThrown() != null) {
                final StringWriter trace = new StringWriter();
                record.getThrown().printStackTrace(new PrintWriter(trace));
                line.append(trace);
            }
            return line.toString();
        }

        private static String shortName(final String name) {
            if (name == null || name.isEmpty()) {
                return "-";
            }
            return name.substring(name.lastIndexOf('.') + 1);
        }
    }

    /**
     * Writes the log to a file and renames it once it reaches its limit: {@code server.log} becomes
     * {@code server.log.1}, {@code server.log.1} becomes {@code server.log.2}, and so on up to the number kept.
     */
    static final class RotatingFile extends Handler {

        private final Path file;
        private final long limit;
        private final int kept;
        private Writer writer;
        private long size;

        /**
         * Opens the log, renaming it first if it is already past its limit.
         *
         * @param file  the log
         * @param limit size from which it is renamed
         * @param kept  number of older logs kept
         * @throws UncheckedIOException if the file cannot be opened
         */
        RotatingFile(final Path file, final long limit, final int kept) {
            this.file = file;
            this.limit = limit;
            this.kept = kept;
            try {
                Files.createDirectories(file.getParent());
                if (Files.isRegularFile(file) && Files.size(file) >= limit) {
                    rotate();
                }
                open();
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public synchronized void publish(final LogRecord record) {
            if (!isLoggable(record) || writer == null) {
                return;
            }
            final String line = getFormatter().format(record);
            try {
                writer.write(line);
                writer.flush();
                size += line.getBytes(StandardCharsets.UTF_8).length;
                if (size >= limit) {
                    writer.close();
                    rotate();
                    open();
                }
            } catch (final IOException e) {
                reportError(e.getMessage(), e, java.util.logging.ErrorManager.WRITE_FAILURE);
            }
        }

        @Override
        public synchronized void flush() {
            try {
                if (writer != null) {
                    writer.flush();
                }
            } catch (final IOException e) {
                reportError(e.getMessage(), e, java.util.logging.ErrorManager.FLUSH_FAILURE);
            }
        }

        @Override
        public synchronized void close() {
            try {
                if (writer != null) {
                    writer.close();
                }
            } catch (final IOException e) {
                reportError(e.getMessage(), e, java.util.logging.ErrorManager.CLOSE_FAILURE);
            }
            writer = null;
        }

        private void open() throws IOException {
            writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
            size = Files.size(file);
        }

        private void rotate() throws IOException {
            Files.deleteIfExists(older(kept));
            for (int index = kept - 1; index >= 1; index--) {
                if (Files.exists(older(index))) {
                    Files.move(older(index), older(index + 1), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            if (Files.exists(file)) {
                Files.move(file, older(1), StandardCopyOption.REPLACE_EXISTING);
            }
        }

        private Path older(final int index) {
            return file.resolveSibling(file.getFileName() + "." + index);
        }
    }
}
