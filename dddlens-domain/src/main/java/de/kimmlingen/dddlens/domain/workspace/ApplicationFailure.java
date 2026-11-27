package de.kimmlingen.dddlens.domain.workspace;

import java.util.List;
import java.util.Objects;

/**
 * Why documenting an application failed.
 *
 * @param stage   step that failed
 * @param message cause
 * @param logTail last lines of the build output for a failed build; empty otherwise
 */
public record ApplicationFailure(FailureStage stage, String message, List<String> logTail) {

    /**
     * Validates the components and copies the lines.
     *
     * @param stage   step that failed
     * @param message cause; must not be blank
     * @param logTail lines or {@code null}
     */
    public ApplicationFailure {
        Objects.requireNonNull(stage, "stage");
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
        logTail = logTail == null ? List.of() : List.copyOf(logTail);
    }

    /**
     * Failure without build output.
     *
     * @param stage   step that failed
     * @param message cause
     * @return the failure
     */
    public static ApplicationFailure of(final FailureStage stage, final String message) {
        return new ApplicationFailure(stage, message, List.of());
    }
}
