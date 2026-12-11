package de.kimmlingen.dddlens.domain.frontend;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a route reaches: the components it shows with their children, the members of services and store elements
 * they call, and in the end the calls of interfaces. Only what the code shows is followed.
 */
public final class FrontendReach {

    private static final String ACTION = "action:";

    /**
     * What a route reaches.
     *
     * @param components the components, the one of the route first
     * @param members    the members of services and store elements reached, as {@code Service.member}
     * @param calls      the calls of interfaces reached
     */
    public record Reached(Set<String> components, Set<String> members, Set<ApiCall> calls) {

        /**
         * Copies the sets and keeps their order.
         *
         * @param components {@code null} becomes empty
         * @param members    {@code null} becomes empty
         * @param calls      {@code null} becomes empty
         */
        public Reached {
            components = ordered(components);
            members = ordered(members);
            calls = ordered(calls);
        }

        private static <T> Set<T> ordered(final Set<T> values) {
            return values == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(values));
        }
    }

    /**
     * Follows a route.
     *
     * @param frontend the frontend
     * @param route    one of its routes
     * @return what it reaches; nothing for a redirect
     */
    public Reached reach(final FrontendApplication frontend, final Route route) {
        final Set<String> components = new LinkedHashSet<>();
        final Deque<String> open = new ArrayDeque<>();
        if (route.component() != null) {
            open.add(route.component());
        }
        // the components shown on every route, e.g. the one the application starts with, belong to each route
        // that shows something
        if (route.redirect() == null) {
            open.addAll(frontend.shell());
        }
        while (!open.isEmpty()) {
            final String name = open.poll();
            if (components.add(name)) {
                frontend.component(name).ifPresent(component -> open.addAll(component.children()));
            }
        }
        final Set<String> members = new LinkedHashSet<>();
        final Deque<String> calls = new ArrayDeque<>();
        components.forEach(name -> frontend.component(name).ifPresent(component -> calls.addAll(component.calls())));
        while (!calls.isEmpty()) {
            final String call = calls.poll();
            if (!members.add(call)) {
                continue;
            }
            if (call.startsWith(ACTION)) {
                final String action = call.substring(ACTION.length());
                frontend.store().stream().filter(element -> element.kind() == StoreElement.Kind.EFFECT
                    && element.triggers().contains(action)).forEach(effect -> calls.addAll(effect.calls()));
                continue;
            }
            final int dot = call.indexOf('.');
            if (dot < 0) {
                continue;
            }
            final String owner = call.substring(0, dot);
            final String member = call.substring(dot + 1);
            frontend.service(owner).ifPresent(service -> calls.addAll(service.callsOf(member)));
            frontend.store().stream().filter(element -> element.kind() == StoreElement.Kind.METHOD
                && element.name().equals(call)).forEach(method -> calls.addAll(method.calls()));
        }
        final Set<ApiCall> reached = new LinkedHashSet<>();
        for (final ApiCall apiCall : frontend.calls()) {
            if (members.contains(apiCall.owner() + "." + apiCall.member()) || components.contains(apiCall.owner())) {
                reached.add(apiCall);
            }
        }
        return new Reached(components, members, reached);
    }

    /**
     * The calls of interfaces no route reaches.
     *
     * @param frontend the frontend
     * @return the calls, in the order of the frontend
     */
    public List<ApiCall> unreachable(final FrontendApplication frontend) {
        final Set<ApiCall> reached = new LinkedHashSet<>();
        frontend.allRoutes().forEach(route -> reached.addAll(reach(frontend, route).calls()));
        return frontend.calls().stream().filter(call -> !call.generated() && !reached.contains(call)).toList();
    }
}
