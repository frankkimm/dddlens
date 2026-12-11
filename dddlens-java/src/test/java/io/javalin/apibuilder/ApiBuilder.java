package io.javalin.apibuilder;

import java.util.function.Consumer;

/** Stand-in of the static route builder of Javalin for the tests. */
public final class ApiBuilder {

    private ApiBuilder() {
    }

    /**
     * Groups routes below a path.
     *
     * @param path  the path
     * @param group the routes of the group
     */
    public static void path(final String path, final Runnable group) {
        group.run();
    }

    /**
     * Registers a DELETE route.
     *
     * @param path    the path
     * @param handler the handler
     */
    public static void delete(final String path, final Consumer<Object> handler) {
        handler.accept(path);
    }
}
