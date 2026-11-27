package de.kimmlingen.dddlens.adapter.out.process;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Turns a command as typed in a terminal into the arguments of a process of the system shell, so that commands such
 * as {@code mvn} are found like in a terminal ({@code mvn.cmd} on Windows).
 */
final class ShellCommand {

    private ShellCommand() {
    }

    /**
     * Arguments for the shell of the running system.
     *
     * @param command the command
     * @return the process arguments
     */
    static List<String> of(final String command) {
        return of(command, System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
    }

    /**
     * Arguments for the shell of Windows or of other systems.
     *
     * @param command the command
     * @param windows {@code true} for {@code cmd.exe}, {@code false} for {@code /bin/sh}
     * @return the process arguments
     */
    static List<String> of(final String command, final boolean windows) {
        Objects.requireNonNull(command, "command");
        return windows ? List.of("cmd.exe", "/c", command) : List.of("/bin/sh", "-c", command);
    }
}
