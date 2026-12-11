package de.kimmlingen.dddlens.domain.system;

/**
 * A contract channel an external system sends to or receives from, as the workspace declares it.
 *
 * @param contract     the channel: its name, or {@code specification#channel} if several contracts describe channels
 * @param subscription the subscription the system reads through, e.g. its own queue on a channel with one to many
 *                     distribution; {@code null} if it reads the channel itself
 */
public record ChannelUse(String contract, String subscription) {

    /**
     * Validates the channel; a blank subscription becomes {@code null}.
     *
     * @param contract     channel, not blank; it is stripped
     * @param subscription subscription or {@code null}
     */
    public ChannelUse {
        if (contract == null || contract.isBlank()) {
            throw new IllegalArgumentException("a channel use needs a contract channel");
        }
        contract = contract.strip();
        subscription = subscription == null || subscription.isBlank() ? null : subscription.strip();
    }

    /**
     * Name of the specification, if the reference names one.
     *
     * @return the part before {@code #}, or {@code null}
     */
    public String specification() {
        final int hash = contract.indexOf('#');
        return hash < 0 ? null : contract.substring(0, hash);
    }

    /**
     * Name of the channel within its specification.
     *
     * @return the part after {@code #}, or the whole reference
     */
    public String channel() {
        final int hash = contract.indexOf('#');
        return hash < 0 ? contract : contract.substring(hash + 1);
    }
}
