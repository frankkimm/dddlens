package de.kimmlingen.dddlens.domain.process;

import java.util.Locale;

/**
 * Time an event waits for, as written in the model; it is not evaluated.
 *
 * @param kind       point in time, duration or cycle
 * @param expression the text of the model, e.g. {@code PT5M}
 */
public record Timer(Kind kind, String expression) {

    /**
     * Validates the components.
     *
     * @param kind       kind; not {@code null}
     * @param expression text; {@code null} becomes empty, it is stripped
     */
    public Timer {
        if (kind == null) {
            throw new IllegalArgumentException("a timer needs a kind");
        }
        expression = expression == null ? "" : expression.strip();
    }

    /**
     * Kind of a time.
     */
    public enum Kind {

        /** A point in time. */
        DATE,

        /** A duration. */
        DURATION,

        /** A repeating cycle. */
        CYCLE;

        /**
         * Name for exports, e.g. {@code duration}.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
