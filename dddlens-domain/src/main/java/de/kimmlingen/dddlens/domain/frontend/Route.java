package de.kimmlingen.dddlens.domain.frontend;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A route of a frontend: a path the user navigates to and the component it shows.
 *
 * @param path      the full path with the paths of its parents, without leading slash; empty for the root
 * @param component name of the component it shows; {@code null} for a redirect or a route with children only
 * @param redirect  the path it redirects to; {@code null} if it shows a component
 * @param lazy      {@code true} if its component or children are loaded on demand
 * @param children  the child routes
 * @param source    where it is declared
 */
public record Route(String path, String component, String redirect, boolean lazy, List<Route> children,
        SourceLocation source) {

    /**
     * Copies the children.
     *
     * @param path      not {@code null}; a leading slash is removed
     * @param component any
     * @param redirect  any
     * @param lazy      any
     * @param children  {@code null} becomes empty
     * @param source    not {@code null}
     */
    public Route {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(source, "source");
        path = path.startsWith("/") ? path.substring(1) : path;
        children = children == null ? List.of() : List.copyOf(children);
    }

    /**
     * Identifies the route within its frontend.
     *
     * @return the path, {@code /} for the root
     */
    public String id() {
        return path.isEmpty() ? "/" : path;
    }

    /**
     * Returns this route and all routes below it.
     *
     * @return the routes, this one first
     */
    public List<Route> flatten() {
        final List<Route> all = new ArrayList<>();
        all.add(this);
        children.forEach(child -> all.addAll(child.flatten()));
        return List.copyOf(all);
    }
}
