package de.kimmlingen.dddlens.domain.frontend;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A frontend read from its sources: routes, components, services, store elements and the calls of interfaces.
 *
 * @param name            name of the frontend in the workspace
 * @param framework       identifier of the framework the extension recognised, e.g. the one of its technology
 * @param routes          the top routes, each with its children
 * @param components      own and external components
 * @param services        the services
 * @param store           actions, effects and store methods
 * @param calls           the calls of interfaces
 * @param missingPackages packages the frontend uses whose code is not available
 * @param shell           components shown on every route, e.g. the one the application starts with
 */
public record FrontendApplication(String name, String framework, List<Route> routes,
        List<FrontendComponent> components, List<FrontendService> services, List<StoreElement> store,
        List<ApiCall> calls, List<String> missingPackages, List<String> shell) {

    /**
     * Copies the lists.
     *
     * @param name            not {@code null}
     * @param framework       any
     * @param routes          {@code null} becomes empty
     * @param components      {@code null} becomes empty
     * @param services        {@code null} becomes empty
     * @param store           {@code null} becomes empty
     * @param calls           {@code null} becomes empty
     * @param missingPackages {@code null} becomes empty
     * @param shell           {@code null} becomes empty
     */
    public FrontendApplication {
        Objects.requireNonNull(name, "name");
        routes = routes == null ? List.of() : List.copyOf(routes);
        components = components == null ? List.of() : List.copyOf(components);
        services = services == null ? List.of() : List.copyOf(services);
        store = store == null ? List.of() : List.copyOf(store);
        calls = calls == null ? List.of() : List.copyOf(calls);
        missingPackages = missingPackages == null ? List.of() : List.copyOf(missingPackages);
        shell = shell == null ? List.of() : List.copyOf(shell);
    }

    /**
     * Creates a frontend without components shown on every route.
     *
     * @param name            not {@code null}
     * @param framework       any
     * @param routes          the top routes
     * @param components      own and external components
     * @param services        the services
     * @param store           actions, effects and store methods
     * @param calls           the calls of interfaces
     * @param missingPackages packages whose code is not available
     */
    public FrontendApplication(final String name, final String framework, final List<Route> routes,
            final List<FrontendComponent> components, final List<FrontendService> services,
            final List<StoreElement> store, final List<ApiCall> calls, final List<String> missingPackages) {
        this(name, framework, routes, components, services, store, calls, missingPackages, List.of());
    }

    /**
     * Returns all routes, the children after their parents.
     *
     * @return the routes
     */
    public List<Route> allRoutes() {
        return routes.stream().flatMap(route -> route.flatten().stream()).toList();
    }

    /**
     * Finds a component by name.
     *
     * @param component name of the component
     * @return the component, if known
     */
    public Optional<FrontendComponent> component(final String component) {
        return components.stream().filter(candidate -> candidate.name().equals(component)).findFirst();
    }

    /**
     * Finds a service by name.
     *
     * @param service name of the service
     * @return the service, if known
     */
    public Optional<FrontendService> service(final String service) {
        return services.stream().filter(candidate -> candidate.name().equals(service)).findFirst();
    }
}
