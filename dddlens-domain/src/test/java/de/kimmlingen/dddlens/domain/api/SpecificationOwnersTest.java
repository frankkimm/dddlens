package de.kimmlingen.dddlens.domain.api;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SpecificationOwners")
class SpecificationOwnersTest {

    private static final ApiSpecification ORDERS = new ApiSpecification("orders", "orders.yaml", List.of(
        new ApiOperation("orders", "findOrder", "GET", "/orders/{orderId}"),
        new ApiOperation("orders", "placeOrder", "POST", "/orders")));

    @Test
    @DisplayName("gives a specification to the application whose endpoints cover most of its operations")
    void shouldAssignToTheApplicationWithMostEndpoints() {
        final Map<String, List<ApiSpecification>> owners = SpecificationOwners.assign(List.of(ORDERS), Map.of(
            "billing", List.of(new ApiEndpoint("billing", "GET", "/orders/{id}", "BillingController", "find")),
            "shop", List.of(new ApiEndpoint("shop", "GET", "/orders/{id}", "OrderController", "findOrder"),
                new ApiEndpoint("shop", "POST", "/orders", "OrderController", "placeOrder"))), List.of());

        assertThat(owners).containsOnlyKeys("shop");
    }

    @Test
    @DisplayName("does not give a specification to an application that covers less than half of its operations")
    void shouldNotAssignForAFewMatchingEndpoints() {
        final ApiSpecification other = new ApiSpecification("tasks", "tasks.yaml", List.of(
            new ApiOperation("tasks", "findOrder", "GET", "/orders/{id}"),
            new ApiOperation("tasks", "tasks", "GET", "/tasks"),
            new ApiOperation("tasks", "task", "GET", "/tasks/{id}")));

        assertThat(SpecificationOwners.assign(List.of(other), Map.of("shop", List.of(new ApiEndpoint("shop", "GET",
            "/orders/{id}", "OrderController", "findOrder"))), List.of(new PrefixMapping("/api/a", "a", null),
                new PrefixMapping("/api/b", "b", null)))).containsOnlyKeys(SpecificationOwners.UNASSIGNED);
    }

    @Test
    @DisplayName("without covering endpoints, gives it to the only application of the prefixes, otherwise to none")
    void shouldFallBackToTheOnlyPrefix() {
        assertThat(SpecificationOwners.assign(List.of(ORDERS), Map.of(), List.of(new PrefixMapping("/api", "shop",
            null)))).containsOnlyKeys("shop");
        assertThat(SpecificationOwners.assign(List.of(ORDERS), Map.of(), List.of(new PrefixMapping("/api/a", "a",
            null), new PrefixMapping("/api/b", "b", null)))).containsOnlyKeys(SpecificationOwners.UNASSIGNED);
    }
}
