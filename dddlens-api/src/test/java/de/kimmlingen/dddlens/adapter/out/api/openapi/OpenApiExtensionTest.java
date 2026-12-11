package de.kimmlingen.dddlens.adapter.out.api.openapi;

import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.spi.ApiDescriptionExtension;
import java.util.ServiceLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OpenApiExtension")
class OpenApiExtensionTest {

    private final OpenApiExtension extension = new OpenApiExtension();

    @Test
    @DisplayName("reads the operations of a specification in YAML with the path of its server")
    void shouldReadOperations() {
        final ApiSpecification spec = extension.read("orders.yaml", "file orders.yaml", """
            openapi: 3.0.3
            info: { title: Orders, version: "1" }
            servers: [ { url: "https://example.com/api" } ]
            paths:
              /orders/{id}:
                parameters: [ { name: id, in: path, required: true } ]
                get: { operationId: findOrder }
                delete: { }
              /orders:
                post: { operationId: placeOrder }
            """).orElseThrow();

        assertThat(spec.name()).isEqualTo("Orders");
        assertThat(spec.operations()).containsExactly(
            new ApiOperation("Orders", "findOrder", "GET", "/api/orders/{id}"),
            new ApiOperation("Orders", null, "DELETE", "/api/orders/{id}"),
            new ApiOperation("Orders", "placeOrder", "POST", "/api/orders"));
    }

    @Test
    @DisplayName("reads JSON as well, and takes the name of the file without a title")
    void shouldReadJson() {
        final ApiSpecification spec = extension.read("ui.json", "file ui.json",
            "{\"openapi\":\"3.1.0\",\"paths\":{\"/api/query/status\":{\"get\":{\"operationId\":\"getStatus\"}}}}")
            .orElseThrow();

        assertThat(spec.name()).isEqualTo("ui.json");
        assertThat(spec.operations()).singleElement().extracting(ApiOperation::path).isEqualTo("/api/query/status");
    }

    @Test
    @DisplayName("takes no server path from a root or a templated server and skips entries that are no operations")
    void shouldIgnoreServersWithoutPath() {
        for (final String url : new String[] {"https://example.com/", "https://{host}/api", ""}) {
            final ApiSpecification spec = extension.read("a.yaml", "a.yaml", """
                openapi: 3.0.3
                servers: [ { url: "%s" } ]
                paths:
                  /status:
                    summary: Status
                    get: { operationId: getStatus }
                    post: not an object
                """.formatted(url)).orElseThrow();

            assertThat(spec.operations()).as(url).containsExactly(
                new ApiOperation("a.yaml", "getStatus", "GET", "/status"));
        }
    }

    @Test
    @DisplayName("leaves texts alone that are no OpenAPI specification")
    void shouldIgnoreOtherTexts() {
        assertThat(extension.read("a", "a", "version: 1\nbasePackage: com.example")).isEmpty();
        assertThat(extension.read("a", "a", "{ not yaml: [")).isEmpty();
    }

    @Test
    @DisplayName("is found as extension for descriptions of interfaces")
    void shouldBeFound() {
        assertThat(ServiceLoader.load(ApiDescriptionExtension.class).stream().map(ServiceLoader.Provider::type))
            .contains(OpenApiExtension.class);
    }
}
