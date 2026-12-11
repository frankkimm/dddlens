package de.kimmlingen.dddlens.spi;

/**
 * Raised by an extension that cannot do its work, or by dddlens when an extension cannot be loaded. The run stops
 * with the identifier of the extension and the cause.
 */
public class ExtensionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what went wrong, naming the extension
     */
    public ExtensionException(final String message) {
        super(message);
    }

    /**
     * Creates the exception with a cause.
     *
     * @param message what went wrong, naming the extension
     * @param cause   the cause
     */
    public ExtensionException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
