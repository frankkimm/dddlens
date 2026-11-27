package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Where a use case view starts.
 *
 * @param kind       kind of the entry
 * @param type       the use case interface, the service class or the receiving adapter
 * @param channel    name of the channel a message receiver listens to; {@code null} otherwise
 * @param operations public methods of the entry that start the use case, sorted
 */
public record EntryPoint(EntryKind kind, TypeRef type, String channel, List<String> operations) {

    /**
     * Validates the components and copies the operations.
     *
     * @param kind       kind; required
     * @param type       type; required
     * @param channel    channel or {@code null}
     * @param operations operations or {@code null} for none
     */
    public EntryPoint {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(type, "type");
        operations = operations == null ? List.of() : operations.stream().sorted().distinct().toList();
    }

    /**
     * Returns the name of the view: the simple name of the entry.
     *
     * @return the name
     */
    public String name() {
        return type.simpleName();
    }
}
