package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.PathMappings;
import de.kimmlingen.dddlens.adapter.out.java.jaxrs.JaxRsTechnology;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Optional;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Jakarta REST endpoints")
class HttpEndpointsTest {

    private static final JaxRsTechnology JAX_RS = new JaxRsTechnology();

    @Test
    @DisplayName("reads method and path of type and method")
    void shouldReadEndpoint() {
        final TypeDescription api = TypeDescription.ForLoadedType.of(OrdersApi.class);
        final String typePath = PathMappings.typePath(type(api), List.of(), JAX_RS::path).orElse("");

        assertThat(typePath).isEqualTo("/orders");
        assertThat(JAX_RS.endpoint(BytecodeModel.method(method(api, "find")), typePath)).get()
            .isEqualTo(new HttpEndpoint("GET", "/orders", "/{id}"));
        assertThat(JAX_RS.endpoint(BytecodeModel.method(method(api, "create")), typePath)).get()
            .extracting(HttpEndpoint::path).isEqualTo("/orders");
    }

    @Test
    @DisplayName("finds no endpoint for a method without HTTP method")
    void shouldIgnoreMethodWithoutHttpMethod() {
        final TypeDescription api = TypeDescription.ForLoadedType.of(OrdersApi.class);

        assertThat(JAX_RS.endpoint(BytecodeModel.method(method(api, "plain")), "/orders")).isEmpty();
    }

    @Test
    @DisplayName("reads the HTTP method of an own method annotation marked with HttpMethod")
    void shouldReadMetaAnnotation() {
        final TypeDescription api = TypeDescription.ForLoadedType.of(OrdersApi.class);

        assertThat(JAX_RS.endpoint(BytecodeModel.method(method(api, "merge")), "/orders")).get()
            .extracting(HttpEndpoint::method).isEqualTo("MERGE");
    }

    @Test
    @DisplayName("takes the path of the nearest supertype if the type has none")
    void shouldInheritTypePath() {
        final TypeDescription client = TypeDescription.ForLoadedType.of(OrdersClient.class);
        final TypeDescription api = TypeDescription.ForLoadedType.of(OrdersApi.class);

        assertThat(PathMappings.typePath(type(client), List.of(type(api)), JAX_RS::path).orElse(""))
            .isEqualTo("/orders");
        assertThat(PathMappings.typePath(type(client), List.of(), JAX_RS::path)).isEmpty();
    }

    @Test
    @DisplayName("reads the own path of a class and an empty path")
    void shouldReadClassPath() {
        assertThat(JAX_RS.path(type(TypeDescription.ForLoadedType.of(OrdersResource.class))))
            .contains("/internal/orders");
        assertThat(JAX_RS.path(type(TypeDescription.ForLoadedType.of(EmptyPathApi.class)))).contains("");
        assertThat(JAX_RS.path(type(TypeDescription.ForLoadedType.of(OrdersClient.class)))).isEmpty();
    }

    private static JavaType type(final TypeDescription type) {
        return BytecodeModel.type(type, null);
    }

    private static MethodDescription method(final TypeDescription type, final String name) {
        return type.getDeclaredMethods().stream().filter(candidate -> candidate.getName().equals(name)).findFirst()
            .orElseThrow();
    }

    /**
     * Own HTTP method.
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @HttpMethod("MERGE")
    @interface Merge {
    }

    @Path("/orders")
    interface OrdersApi {

        @GET
        @Path("/{id}")
        String find(String id);

        @POST
        String create(String order);

        @Merge
        void merge(String order);

        void plain();
    }

    interface OrdersClient extends OrdersApi {
    }

    @Path("")
    interface EmptyPathApi {
    }

    @Path("/internal/orders")
    abstract static class OrdersResource implements OrdersApi {
    }
}
