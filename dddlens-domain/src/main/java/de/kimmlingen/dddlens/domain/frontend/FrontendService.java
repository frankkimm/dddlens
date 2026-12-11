package de.kimmlingen.dddlens.domain.frontend;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A service of a frontend: a class the components inject, whose members call members of other services or
 * interfaces.
 *
 * @param name     name of the class
 * @param source   where it is declared
 * @param injected names of the services and stores it injects
 * @param members  per member the members of other services it calls, as {@code Service.member}, and the actions it
 *                 dispatches, as {@code action:<type>}; calls of interfaces are {@link ApiCall}s of the member
 */
public record FrontendService(String name, SourceLocation source, List<String> injected,
        Map<String, List<String>> members) {

    /**
     * Copies the collections.
     *
     * @param name     not {@code null}
     * @param source   not {@code null}
     * @param injected {@code null} becomes empty
     * @param members  {@code null} becomes empty; the order is kept
     */
    public FrontendService {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(source, "source");
        injected = injected == null ? List.of() : List.copyOf(injected);
        final Map<String, List<String>> copy = new LinkedHashMap<>();
        if (members != null) {
            members.forEach((member, calls) -> copy.put(member, calls == null ? List.of() : List.copyOf(calls)));
        }
        members = Collections.unmodifiableMap(copy);
    }

    /**
     * Returns what a member calls.
     *
     * @param member name of the member
     * @return its calls; empty if it calls nothing or is unknown
     */
    public List<String> callsOf(final String member) {
        return members.getOrDefault(member, List.of());
    }
}
