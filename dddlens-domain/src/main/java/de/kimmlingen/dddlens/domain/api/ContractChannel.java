package de.kimmlingen.dddlens.domain.api;

import java.util.List;

/**
 * A channel a contract describes: the place messages go to, with its address and its messages.
 *
 * @param name        name of the channel in the contract, unique within it
 * @param address     address of the channel, or {@code null} if the contract leaves it open
 * @param title       title for people, or {@code null}
 * @param description description, or {@code null}
 * @param messages    messages the channel carries
 */
public record ContractChannel(String name, AddressTemplate address, String title, String description,
        List<ContractMessage> messages) implements Comparable<ContractChannel> {

    /**
     * Validates the name and copies the messages; blank texts become {@code null}.
     *
     * @param name        name, not blank; it is stripped
     * @param address     address or {@code null}
     * @param title       title or {@code null}
     * @param description description or {@code null}
     * @param messages    messages; {@code null} becomes empty
     */
    public ContractChannel {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a channel needs a name");
        }
        name = name.strip();
        title = title == null || title.isBlank() ? null : title.strip();
        description = description == null || description.isBlank() ? null : description.strip();
        messages = messages == null ? List.of() : List.copyOf(messages);
    }

    /**
     * Tells whether an address used in code or configuration is the address of this channel.
     *
     * @param value the address
     * @return {@code true} if the channel has an address and it matches
     */
    public boolean hasAddress(final String value) {
        return address != null && address.matches(value);
    }

    /**
     * Tells whether a type of the code carries one of the messages of this channel.
     *
     * @param simpleName simple name of the type
     * @return {@code true} if one of the messages is carried by the type
     */
    public boolean carries(final String simpleName) {
        return messages.stream().anyMatch(message -> message.carriedBy(simpleName));
    }

    /** {@inheritDoc}. */
    @Override
    public int compareTo(final ContractChannel other) {
        return name.compareTo(other.name);
    }
}
