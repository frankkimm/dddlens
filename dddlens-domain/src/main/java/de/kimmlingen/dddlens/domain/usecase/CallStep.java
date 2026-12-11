package de.kimmlingen.dddlens.domain.usecase;

import java.util.Comparator;
import java.util.Objects;

/**
 * A call that makes an edge of a use case: the calling participant and its method, the called type and its method,
 * and the source line of the call.
 *
 * @param from   qualified name of the calling type
 * @param method name of the calling method
 * @param to     qualified name of the called type
 * @param called name of the called method
 * @param line   source line of the call in the calling type, from 1; {@code 0} if the class names no lines
 */
public record CallStep(String from, String method, String to, String called, int line)
        implements Comparable<CallStep> {

    /** Ordered by names only, so that the order does not depend on how a compiler names the lines. */
    private static final Comparator<CallStep> ORDER = Comparator.comparing(CallStep::from)
        .thenComparing(CallStep::to).thenComparing(CallStep::method).thenComparing(CallStep::called)
        .thenComparingInt(CallStep::line);

    /**
     * Validates the components.
     *
     * @param from   caller; required
     * @param method calling method; required
     * @param to     callee; required
     * @param called called method; required
     * @param line   line; negative becomes {@code 0}
     */
    public CallStep {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(called, "called");
        line = Math.max(0, line);
    }

    @Override
    public int compareTo(final CallStep other) {
        return ORDER.compare(this, other);
    }
}
