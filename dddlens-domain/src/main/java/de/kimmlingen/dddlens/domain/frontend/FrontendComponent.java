package de.kimmlingen.dddlens.domain.frontend;

import java.util.List;
import java.util.Objects;

/**
 * A component of a frontend: its own, read from the sources, or an external one known only by its selector.
 *
 * @param name           name of the class; for an external component its selector
 * @param selector       the element name it is used by in templates; {@code null} if it has none
 * @param source         where it is declared; {@code null} for an external one
 * @param external       {@code true} if its code is not part of the frontend, e.g. from a design system
 * @param packageName    the package an external component comes from, if the imports tell it; {@code null}
 *                       otherwise
 * @param children       names of the components its template uses
 * @param injected       names of the services and stores it injects
 * @param calls          calls of members of injected services and stores, as {@code Service.member}, and actions
 *                       it dispatches, as {@code action:<type>}
 */
public record FrontendComponent(String name, String selector, SourceLocation source, boolean external,
        String packageName, List<String> children, List<String> injected, List<String> calls) {

    /**
     * Copies the lists.
     *
     * @param name        not {@code null}
     * @param selector    any
     * @param source      any
     * @param external    any
     * @param packageName any
     * @param children    {@code null} becomes empty
     * @param injected    {@code null} becomes empty
     * @param calls       {@code null} becomes empty
     */
    public FrontendComponent {
        Objects.requireNonNull(name, "name");
        children = children == null ? List.of() : List.copyOf(children);
        injected = injected == null ? List.of() : List.copyOf(injected);
        calls = calls == null ? List.of() : List.copyOf(calls);
    }
}
