package de.kimmlingen.dddlens.domain.workspace;

/**
 * Rule of a workspace that is broken.
 *
 * @param application name of the application concerned; {@code null} for the workspace as a whole
 * @param message     description
 */
public record WorkspaceViolation(String application, String message) {

    /**
     * Validates the message.
     *
     * @param application application or {@code null}
     * @param message     description; must not be blank
     */
    public WorkspaceViolation {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
    }

    /**
     * Returns the violation as one line.
     *
     * @return {@code application: message} or the message alone
     */
    @Override
    public String toString() {
        return application == null ? message : application + ": " + message;
    }
}
