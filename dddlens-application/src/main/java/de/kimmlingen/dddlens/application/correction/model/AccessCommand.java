package de.kimmlingen.dddlens.application.correction.model;

import java.util.Objects;

/**
 * Setting the access of a port method to a table, as the browser sends it, for a preview or to save it.
 *
 * @param application name of the application
 * @param useCase     qualified name of the entry of the use case the table is shown in
 * @param method      the port method, {@code Type.method} with the qualified name of the port
 * @param table       name of the table
 * @param access      {@code read}, {@code write} or {@code none}; {@code null} to remove the setting
 * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
 */
public record AccessCommand(String application, String useCase, String method, String table, String access,
        String fingerprint) {

    /**
     * Checks the values.
     *
     * @param application not {@code null}
     * @param useCase     not {@code null}
     * @param method      not {@code null}
     * @param table       not {@code null}
     * @param access      any
     * @param fingerprint any
     */
    public AccessCommand {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(useCase, "useCase");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(table, "table");
    }
}
