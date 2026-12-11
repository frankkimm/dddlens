package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.port.out.BuildPort;
import de.kimmlingen.dddlens.domain.workspace.Build;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Runs a build command with the system shell in the project directory. Standard and error output go together to the
 * log file (UTF-8) and line by line to the caller; after the time limit the command and all its child processes are
 * stopped.
 */
public class ProcessBuildAdapter implements BuildPort {

    private static final Duration DRAIN = Duration.ofSeconds(10);

    /**
     * {@inheritDoc}.
     */
    @Override
    public BuildRun run(final Build build, final Duration timeout, final Path log, final Consumer<String> lines) {
        if (!Files.isDirectory(build.directory())) {
            throw new DddlensException(DddlensException.BUILD_FAILED,
                "Project directory not found: " + build.directory());
        }
        final long start = System.nanoTime();
        final Process process;
        try {
            Files.createDirectories(log.toAbsolutePath().getParent());
            process = new ProcessBuilder(ShellCommand.of(build.command())).directory(build.directory().toFile())
                .redirectErrorStream(true).start();
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.BUILD_FAILED,
                "Cannot start '" + build.command() + "' in " + build.directory() + ": " + e.getMessage(), e);
        }
        closeInput(process);
        final Deque<String> tail = new ArrayDeque<>();
        final Thread reader = Thread.ofVirtual().start(() -> copy(process, log, lines, tail));
        try {
            final boolean ended = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!ended) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                process.waitFor(DRAIN.toMillis(), TimeUnit.MILLISECONDS);
            }
            reader.join(DRAIN);
            final Duration duration = Duration.ofNanos(System.nanoTime() - start);
            synchronized (tail) {
                return new BuildRun(ended ? process.exitValue() : -1, !ended, duration, log, List.copyOf(tail));
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new DddlensException(DddlensException.BUILD_FAILED, "Interrupted while building", e);
        }
    }

    private static void closeInput(final Process process) {
        try {
            process.getOutputStream().close();
        } catch (final IOException e) {
            // the command reads no input; nothing to do if the stream is already gone
        }
    }

    private static void copy(final Process process, final Path log, final Consumer<String> lines,
            final Deque<String> tail) {
        final Charset charset = Charset.forName(System.getProperty("native.encoding", "UTF-8"),
            StandardCharsets.UTF_8);
        try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(), charset));
                BufferedWriter out = Files.newBufferedWriter(log, StandardCharsets.UTF_8)) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                out.write(line);
                out.write('\n');
                lines.accept(line);
                synchronized (tail) {
                    tail.addLast(line);
                    if (tail.size() > BuildRun.TAIL_LINES) {
                        tail.removeFirst();
                    }
                }
            }
        } catch (final IOException e) {
            synchronized (tail) {
                tail.addLast("dddlens: build output incomplete: " + e.getMessage());
            }
        }
    }
}
