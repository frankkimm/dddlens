package de.kimmlingen.dddlens.domain.adapter;

import java.time.Duration;

/**
 * What a client does itself when a call fails or takes long, as its code declares it, e.g. with the annotations of
 * MicroProfile Fault Tolerance. A mesh that retries or limits the time of the same connection again doubles it.
 *
 * @param retries how often a failed call is repeated; {@code null} if the client does not repeat
 * @param timeout how long a call may take; {@code null} if the client sets no time limit
 */
public record ClientResilience(Integer retries, Duration timeout) {

    /** A client that neither repeats nor limits the time. */
    public static final ClientResilience NONE = new ClientResilience(null, null);

    /**
     * Validates.
     *
     * @param retries negative becomes {@code null}
     * @param timeout zero or negative becomes {@code null}
     */
    public ClientResilience {
        retries = retries == null || retries < 0 ? null : retries;
        timeout = timeout == null || timeout.isZero() || timeout.isNegative() ? null : timeout;
    }

    /**
     * Tells whether the client repeats failed calls.
     *
     * @return {@code true} with at least one repetition
     */
    public boolean retrying() {
        return retries != null && retries > 0;
    }

    /**
     * Returns this resilience with what the other one adds, e.g. that of a method over that of its type.
     *
     * @param other the other one; {@code null} for none
     * @return the combined resilience, the values of this one first
     */
    public ClientResilience or(final ClientResilience other) {
        if (other == null) {
            return this;
        }
        return new ClientResilience(retries != null ? retries : other.retries,
            timeout != null ? timeout : other.timeout);
    }
}
