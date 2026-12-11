package de.kimmlingen.dddlens.domain.frontend;

import java.util.Locale;
import java.util.Objects;

/**
 * A call of an interface in the code of a frontend, e.g. an HTTP request.
 *
 * @param owner      the class that makes the call
 * @param member     the member of the class that makes it
 * @param verb       the HTTP method in upper case
 * @param path       the path template with {@code {…}} for values only known at run time; {@code null} if it could not
 *                   be resolved
 * @param unresolved why the path could not be resolved; {@code null} if it could
 * @param operation  the operation of a generated client it calls, by its identifier; {@code null} otherwise
 * @param source     where the call is
 * @param generated  {@code true} if the call lies in generated code, which counts as no use of its own
 */
public record ApiCall(String owner, String member, String verb, String path, String unresolved, String operation,
        SourceLocation source, boolean generated) {

    /**
     * Normalises the call.
     *
     * @param owner      not {@code null}
     * @param member     not {@code null}
     * @param verb       not {@code null}; upper case
     * @param path       any; a leading slash is kept as given
     * @param unresolved any; blank becomes {@code null}
     * @param operation  any; blank becomes {@code null}
     * @param source     not {@code null}
     * @param generated  any
     */
    public ApiCall {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(member, "member");
        Objects.requireNonNull(verb, "verb");
        Objects.requireNonNull(source, "source");
        verb = verb.toUpperCase(Locale.ROOT);
        unresolved = unresolved == null || unresolved.isBlank() ? null : unresolved;
        operation = operation == null || operation.isBlank() ? null : operation;
    }

    /**
     * Tells whether the call names its path or its operation.
     *
     * @return {@code true} if it can be matched
     */
    public boolean resolved() {
        return path != null || operation != null;
    }
}
