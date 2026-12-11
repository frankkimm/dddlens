package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.port.out.IdeLauncherPort;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Starts IntelliJ IDEA or VS Code with their own options for a file at a line: {@code --line <n> <file>} and
 * {@code --goto <file>:<n>}. The program goes on alone; a program that ends with an error within the first second,
 * e.g. for an unknown option, counts as failed.
 */
public class ProcessIdeLauncherAdapter implements IdeLauncherPort {

    /** How long a start is watched for an immediate failure. */
    private static final long WATCH_MILLIS = 1_000;

    /**
     * {@inheritDoc}.
     */
    @Override
    public void open(final Path program, final Ide ide, final Path file, final int line) {
        final List<String> command = command(program, ide, file, line);
        try {
            final Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (process.waitFor(WATCH_MILLIS, TimeUnit.MILLISECONDS) && process.exitValue() != 0) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, program + " ended with "
                    + process.exitValue());
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "cannot start " + program + ": "
                + e.getMessage(), e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "interrupted while starting " + program, e);
        }
    }

    /**
     * The command that opens a file at a line.
     *
     * @param program the program
     * @param ide     which environment it is
     * @param file    the file
     * @param line    the line, from 1
     * @return the command
     */
    static List<String> command(final Path program, final Ide ide, final Path file, final int line) {
        final String at = String.valueOf(Math.max(1, line));
        return switch (ide) {
            case INTELLIJ -> List.of(program.toString(), "--line", at, file.toString());
            case VSCODE -> List.of(program.toString(), "--goto", file + ":" + at);
        };
    }
}
