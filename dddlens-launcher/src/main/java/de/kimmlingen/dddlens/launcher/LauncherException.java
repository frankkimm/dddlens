package de.kimmlingen.dddlens.launcher;

/**
 * A failure of the launcher itself, before dddlens starts, with the message for the user and the exit code.
 */
public final class LauncherException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Exit code when the libraries cannot be resolved or a remembered library is missing. */
    public static final int FAILED = 1;

    /** Exit code of an invalid call. */
    public static final int INVALID = 2;

    private final int exitCode;

    /**
     * Creates the failure.
     *
     * @param exitCode the exit code of the launcher
     * @param message  the message for the user; names coordinates and repositories, never credentials
     * @param cause    the cause, or {@code null}
     */
    public LauncherException(final int exitCode, final String message, final Throwable cause) {
        super(message, cause);
        this.exitCode = exitCode;
    }

    /**
     * The exit code of the launcher.
     *
     * @return {@value #FAILED} or {@value #INVALID}
     */
    public int exitCode() {
        return exitCode;
    }
}
