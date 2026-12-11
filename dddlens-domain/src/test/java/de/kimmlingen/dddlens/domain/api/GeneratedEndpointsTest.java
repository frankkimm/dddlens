package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GeneratedEndpoints")
class GeneratedEndpointsTest {

    @Test
    @DisplayName("completes an endpoint of a generated interface from the operation named like its method")
    void shouldCompleteFromTheOperation() {
        final ApiEndpoint generated = new ApiEndpoint("rest", HttpEndpoint.GENERATED, "/api/", "a.OwnerController",
            "getOwner", "a.OwnerController");
        final ApiEndpoint helper = new ApiEndpoint("rest", HttpEndpoint.GENERATED, "/api", "a.OwnerController",
            "toDto", "a.OwnerController");
        final ApiEndpoint declared = new ApiEndpoint("rest", "GET", "/health", "a.Health", "health", "a.Health");
        final ApiSpecification spec = new ApiSpecification("petclinic", "openapi.yml", List.of(
            new ApiOperation("petclinic", "getOwner", "GET", "/owners/{ownerId}"),
            new ApiOperation("petclinic", "listOwners", "GET", "/owners")));

        final Map<String, List<ApiEndpoint>> completed = GeneratedEndpoints.complete(
            Map.of("rest", List.of(generated, helper, declared)), List.of(spec));

        assertThat(completed.get("rest")).extracting(endpoint -> endpoint.verb() + " " + endpoint.path() + " "
            + endpoint.method()).containsExactly("GET /api/owners/{ownerId} getOwner", "GET /health health");
    }

    @Test
    @DisplayName("completes the endpoints of generated interfaces in the model of an application")
    void shouldCompleteTheModel() {
        final TypeRef controller = TypeRef.of("a.OwnerController");
        final Operation generated = new Operation("getOwner", "?", List.of(),
            new HttpEndpoint(HttpEndpoint.GENERATED, "/api", ""));
        final Operation unknown = new Operation("toDto", "?", List.of(),
            new HttpEndpoint(HttpEndpoint.GENERATED, "/api", ""));
        final InboundAdapterInfo adapter = new InboundAdapterInfo(controller, null, null, null, null, "/api",
            List.of(generated, unknown), null, null);
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null,
            new Scope(List.of(), List.of(), Set.of()), new AdapterModel(null, null, List.of(adapter), null, null,
                null, null));
        final ApiSpecification spec = new ApiSpecification("petclinic", "openapi.yml", List.of(
            new ApiOperation("petclinic", "getOwner", "GET", "/petclinic/api/owners/{ownerId}")));

        final ArchitectureModel completed = GeneratedEndpoints.complete(model, List.of(spec));

        assertThat(completed.adapters().inbound().getFirst().endpoints()).extracting(Operation::http)
            .extracting(endpoint -> endpoint.method() + " " + endpoint.path())
            .containsExactly("GET /api/owners/{ownerId}", "GENERATED /api");
        assertThat(GeneratedEndpoints.complete(model, List.of())).isSameAs(model);
    }

    @Test
    @DisplayName("joins the paths with one slash")
    void shouldJoinPaths() {
        assertThat(GeneratedEndpoints.join("/api/", "/owners")).isEqualTo("/api/owners");
        assertThat(GeneratedEndpoints.join("", "owners")).isEqualTo("/owners");
        assertThat(GeneratedEndpoints.join("/", "")).isEqualTo("/");
        assertThat(GeneratedEndpoints.join("/api", "/petclinic/api/owners")).isEqualTo("/api/owners");
    }
}
