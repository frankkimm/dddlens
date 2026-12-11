package io.javalin.config;

import java.util.function.Consumer;

/** Stand-in of the routing configuration of Javalin for the tests: same owner, names and descriptors. */
public class RoutesConfig {

    /**
     * Registers a GET route.
     *
     * @param path    the path
     * @param handler the handler
     * @return this
     */
    public RoutesConfig get(final String path, final Consumer<Object> handler) {
        return this;
    }

    /**
     * Registers a POST route.
     *
     * @param path    the path
     * @param handler the handler
     * @return this
     */
    public RoutesConfig post(final String path, final Consumer<Object> handler) {
        return this;
    }

    /**
     * Registers a stream of server-sent events.
     *
     * @param path   the path
     * @param client the handler of a client
     * @return this
     */
    public RoutesConfig sse(final String path, final Consumer<Object> client) {
        return this;
    }
}
