package de.kimmlingen.dddlens.domain.frontend;

import java.util.List;
import java.util.Objects;

/**
 * An element of the state management of a frontend: an action, an effect that reacts on actions, or a method of a
 * store; each calls services.
 *
 * @param kind     what it is
 * @param name     the type text of an action, the name of an effect or {@code Store.method}
 * @param source   where it is declared
 * @param triggers for an effect the actions it reacts on; empty otherwise
 * @param calls    calls of members of services, as {@code Service.member}
 */
public record StoreElement(Kind kind, String name, SourceLocation source, List<String> triggers, List<String> calls) {

    /** Kinds of store elements. */
    public enum Kind {
        /** An action components dispatch. */
        ACTION,
        /** An effect that reacts on actions. */
        EFFECT,
        /** A method of a store components call. */
        METHOD
    }

    /**
     * Copies the lists.
     *
     * @param kind     not {@code null}
     * @param name     not {@code null}
     * @param source   not {@code null}
     * @param triggers {@code null} becomes empty
     * @param calls    {@code null} becomes empty
     */
    public StoreElement {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(source, "source");
        triggers = triggers == null ? List.of() : List.copyOf(triggers);
        calls = calls == null ? List.of() : List.copyOf(calls);
    }
}
