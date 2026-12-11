package de.kimmlingen.dddlens.application.correction.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A correction of one type as the browser sends it, for a preview or to save it.
 *
 * @param application name of the application
 * @param kind        {@code ASSIGN_ROLE}, {@code EXCLUDE}, {@code ASSIGN_PART} or {@code REMOVE_ENTRY}
 * @param type        qualified name of the type
 * @param roles       names of the roles to assign; empty for the other kinds
 * @param details     details of the role by name, e.g. {@code identity}
 * @param part        name of the part to assign; {@code null} for the other kinds
 * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
 * @param adopted     {@code true} if the correction adopts a proposal of the analysis
 */
public record CorrectionCommand(String application, Kind kind, String type, List<String> roles,
        Map<String, String> details, String part, String fingerprint, boolean adopted) {

    /**
     * Checks and copies the values.
     *
     * @param application not {@code null}
     * @param kind        not {@code null}
     * @param type        not {@code null}
     * @param roles       {@code null} becomes empty
     * @param details     {@code null} becomes empty
     * @param part        any
     * @param fingerprint any
     * @param adopted     any
     */
    public CorrectionCommand {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(type, "type");
        roles = roles == null ? List.of() : List.copyOf(roles);
        details = details == null ? Map.of() : Map.copyOf(details);
    }

    /** Kinds of corrections. */
    public enum Kind {
        /** Give the type roles. */
        ASSIGN_ROLE,
        /** Exclude the type. */
        EXCLUDE,
        /** Put the type into a part. */
        ASSIGN_PART,
        /** Remove its single assignment. */
        REMOVE_ENTRY
    }
}
