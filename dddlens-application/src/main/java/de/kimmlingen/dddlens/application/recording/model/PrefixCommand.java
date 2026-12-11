package de.kimmlingen.dddlens.application.recording.model;

import java.util.Objects;

/**
 * Which application serves a prefix of the addresses of a frontend.
 *
 * @param frontend    the frontend in the workspace
 * @param prefix      the prefix, e.g. {@code /api/orders}
 * @param application the application that serves it; {@code null} removes the prefix
 * @param rewrite     what the prefix becomes on the way to the application; {@code null} if it is kept
 */
public record PrefixCommand(String frontend, String prefix, String application, String rewrite) {

    /**
     * Validates the components.
     *
     * @param frontend    not {@code null}
     * @param prefix      not blank
     * @param application any; blank becomes {@code null}
     * @param rewrite     any
     */
    public PrefixCommand {
        Objects.requireNonNull(frontend, "frontend");
        Objects.requireNonNull(prefix, "prefix");
        if (prefix.isBlank()) {
            throw new IllegalArgumentException("prefix must not be blank");
        }
        application = application == null || application.isBlank() ? null : application;
    }
}
