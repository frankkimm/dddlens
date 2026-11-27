package de.kimmlingen.dddlens.domain.service;

/**
 * Describes an error with its causes on one line, as text for a finding.
 */
public final class FailureChain {

    private static final String SEPARATOR = " <- ";

    private FailureChain() {
    }

    /**
     * Describes an error and its causes, outermost first.
     *
     * @param error the error
     * @return {@code Type: message <- Type: message} without line breaks; empty for {@code null}
     */
    public static String describe(final Throwable error) {
        final StringBuilder text = new StringBuilder();
        Throwable current = error;
        while (current != null) {
            if (!text.isEmpty()) {
                text.append(SEPARATOR);
            }
            text.append(current.getClass().getSimpleName()).append(": ").append(current.getMessage());
            current = current.getCause() == current ? null : current.getCause();
        }
        return text.toString().replace('\n', ' ').replace('\r', ' ');
    }
}
