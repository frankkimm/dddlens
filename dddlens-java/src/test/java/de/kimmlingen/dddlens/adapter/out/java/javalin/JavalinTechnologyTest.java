package de.kimmlingen.dddlens.adapter.out.java.javalin;

import de.kimmlingen.dddlens.domain.adapter.Operation;
import io.javalin.apibuilder.ApiBuilder;
import io.javalin.config.RoutesConfig;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JavalinTechnology")
class JavalinTechnologyTest {

    /** Routes as an application registers them. */
    static final class Routes {

        // not final, so the compiler does not put the value into the code: no constant path
        private String dynamic = "/dynamic";
        private final Files files = new Files();

        void register(final RoutesConfig routes) {
            routes.get("/api/query/apps/{app}", context -> context.hashCode());
            routes.post("/api/command/apps/:app/corrections", this::correct);
            routes.get(dynamic, context -> context.hashCode());
            routes.sse("/api/events", client -> client.hashCode());
            // a bound method reference: the compiler checks the field with Objects.requireNonNull first
            routes.get("/api/files/*", files::serve);
            ApiBuilder.path("/api/admin", () -> ApiBuilder.delete("/copies", context -> context.hashCode()));
        }

        private void correct(final Object context) {
            context.hashCode();
        }
    }

    /** Serves files, the target of a bound method reference. */
    static final class Files {

        void serve(final Object context) {
            context.hashCode();
        }
    }

    @Test
    @DisplayName("reads routes with constant paths, method references and lambdas as handlers, and groups")
    void shouldReadRoutes() throws IOException {
        final List<Operation> routes = JavalinTechnology.routes(classFile(Routes.class));

        assertThat(routes).extracting(route -> route.http().method() + " " + route.http().methodPath())
            .containsExactly("GET /api/query/apps/{app}", "POST /api/command/apps/{app}/corrections",
                "GET /api/events", "GET /api/files/{*}", "DELETE /api/admin/copies");
        assertThat(routes.get(1).name()).isEqualTo("correct");
        assertThat(routes.get(3).name()).isEqualTo("serve");
        assertThat(routes.getFirst().name()).isEqualTo("register");
        assertThat(routes.get(4).name()).as("registered inside a lambda of a group").isEqualTo("register");
    }

    private static byte[] classFile(final Class<?> type) throws IOException {
        try (InputStream in = type.getResourceAsStream(type.getName().substring(type.getName().lastIndexOf('.') + 1)
            + ".class")) {
            return in.readAllBytes();
        }
    }
}
