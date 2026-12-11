package de.kimmlingen.dddlens.domain.api;

import java.util.Objects;

/**
 * Where frontend, specification and backend do not fit together.
 *
 * @param kind    what does not fit
 * @param element what it is about, e.g. the place of a call or the identifier of an operation
 * @param reason  why, in English
 */
public record ApiFinding(Kind kind, String element, String reason) {

    /** Kinds of findings. */
    public enum Kind {
        /** An operation of a specification no call of the frontend uses. */
        UNUSED_OPERATION,
        /** A call or an operation for which no endpoint of the backend exists. */
        NO_ENDPOINT,
        /** A call whose path cannot be told from the code. */
        UNRESOLVED_CALL,
        /** A call no route of the frontend reaches. */
        UNREACHABLE_CALL,
        /** A call or operation that fits more than one target. */
        AMBIGUOUS
    }

    /**
     * Validates the finding.
     *
     * @param kind    not {@code null}
     * @param element not {@code null}
     * @param reason  not {@code null}
     */
    public ApiFinding {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(reason, "reason");
    }
}
