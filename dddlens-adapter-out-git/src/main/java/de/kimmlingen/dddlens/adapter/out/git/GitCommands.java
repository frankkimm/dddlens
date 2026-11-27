package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Runs the installed {@code git} with a list of arguments, never through a shell, with a fixed language of its
 * messages and without prompts. Only reading commands are used.
 */
final class GitCommands {

    private static final long TIMEOUT_SECONDS = 60;

    private final String executable;

    /**
     * Creates the commands.
     *
     * @param executable name or path of the git program
     */
    GitCommands(final String executable) {
        this.executable = executable;
    }

    /**
     * Runs git in a directory.
     *
     * @param directory working directory
     * @param arguments arguments after the program name
     * @return exit code and output
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if git is not installed or does not end in
     *     time
     */
    Result run(final Path directory, final String... arguments) {
        return run(directory, Duration.ofSeconds(TIMEOUT_SECONDS), arguments);
    }

    /**
     * Runs git in a directory with a time limit of its own, e.g. for fetching over the network.
     *
     * @param directory working directory
     * @param timeout   time limit
     * @param arguments arguments after the program name
     * @return exit code and output
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if git is not installed or does not end in
     *     time
     */
    Result run(final Path directory, final Duration timeout, final String... arguments) {
        final List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(List.of(arguments));
        final ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile());
        final Map<String, String> environment = builder.environment();
        environment.put("LC_ALL", "C");
        environment.put("GIT_TERMINAL_PROMPT", "0");
        environment.put("GIT_OPTIONAL_LOCKS", "0");
        final Process process;
        try {
            process = builder.start();
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Cannot run " + executable
                + "; is git installed? " + e.getMessage(), e);
        }
        try {
            process.getOutputStream().close();
            final CompletableFuture<byte[]> errors = CompletableFuture.supplyAsync(() -> readAll(
                process.getErrorStream()));
            final CompletableFuture<byte[]> outputs = CompletableFuture.supplyAsync(() -> readAll(
                process.getInputStream()));
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new DddlensException(DddlensException.INVALID_INPUT, "git did not end within "
                    + timeout.toSeconds() + " s: " + String.join(" ", arguments));
            }
            final byte[] output = outputs.join();
            return new Result(process.exitValue(), new String(output, StandardCharsets.UTF_8),
                new String(errors.join(), StandardCharsets.UTF_8).strip());
        } catch (final IOException | UncheckedIOException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Cannot read the output of git: "
                + e.getMessage(), e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new DddlensException(DddlensException.INVALID_INPUT, "Interrupted while running git", e);
        }
    }

    private static byte[] readAll(final InputStream stream) {
        try (InputStream in = stream) {
            return in.readAllBytes();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Outcome of a git command.
     *
     * @param exitCode exit code
     * @param output   standard output
     * @param errors   error output, stripped
     */
    record Result(int exitCode, String output, String errors) {

        /**
         * Tells whether git succeeded.
         *
         * @return {@code true} for exit code 0
         */
        boolean successful() {
            return exitCode == 0;
        }
    }
}
