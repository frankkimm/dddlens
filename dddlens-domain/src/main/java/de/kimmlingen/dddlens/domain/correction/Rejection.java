package de.kimmlingen.dddlens.domain.correction;

import java.util.Objects;

/**
 * Why a correction is not allowed.
 *
 * @param code  the reason
 * @param field the input the reason is about, e.g. {@code role} or {@code identity}; {@code null} for the whole
 *              correction
 */
public record Rejection(Code code, String field) {

    /**
     * Checks the code.
     *
     * @param code  not {@code null}
     * @param field any
     */
    public Rejection {
        Objects.requireNonNull(code, "code");
    }

    /** Reasons for a rejection. */
    public enum Code {
        /** The type is not part of the model of the application. */
        UNKNOWN_TYPE,
        /** The role of that family comes from the code, which takes precedence over the configuration. */
        CODE_ROLE,
        /** The conventions give the type this role already; the file needs no entry for it. */
        BY_CONVENTION,
        /** No role was chosen. */
        NO_ROLE,
        /** Two roles of the same family. */
        CONFLICTING_ROLES,
        /** An aggregate root or entity without an identity field, or one that the type does not have. */
        MISSING_IDENTITY,
        /** A repository without an aggregate, or with a type that is no aggregate root. */
        UNKNOWN_AGGREGATE,
        /** A detail the chosen role does not have. */
        UNKNOWN_DETAIL,
        /** The part does not exist. */
        UNKNOWN_PART,
        /** There is no single assignment to remove. */
        NO_ENTRY,
        /** A rule without package pattern. */
        NO_PATTERN,
        /** Another rule has this identifier. */
        DUPLICATE_ID,
        /** There is no rule at this position. */
        UNKNOWN_RULE,
        /** A part without name. */
        NO_NAME,
        /** Another part has this name. */
        DUPLICATE_PART,
        /** A part without package patterns. */
        NO_PACKAGES,
        /** A relation between parts names the part. */
        PART_IN_USE,
        /** An access other than read, write or none. */
        INVALID_ACCESS,
        /** The method does not reach the table in the use case. */
        ACCESS_NOT_REACHED
    }
}
