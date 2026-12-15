package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Matching the operations of a contract with the code")
class ContractMatcherTest {

    private static final ApiSpecification PAYMENTS = new ApiSpecification("Payment API", "specs/payment.yaml",
        List.of(new ApiOperation("Payment API", "pay", "POST", "/api/payments"),
            new ApiOperation("Payment API", "getPayment", "GET", "/api/payments/{id}")), null, null, null, "/api");

    private static final ApiSpecification ORDERS = new ApiSpecification("Orders", "specs/orders.yaml",
        List.of(new ApiOperation("Orders", "placeOrder", "POST", "/orders")));

    private final ApiOperation pay = PAYMENTS.operations().getFirst();

    private static ApiEndpoint endpoint(final String verb, final String path, final String method) {
        return new ApiEndpoint("payment", verb, path, "com.example.PaymentsController", method);
    }

    @Test
    @DisplayName("tries the stages in order and leaves several endpoints of one stage unchosen")
    void shouldMatchInStages() {
        assertThat(ContractMatcher.endpoint(PAYMENTS, pay, List.of(endpoint("POST", "/api/payments", "a")), null)
            .stage()).isEqualTo(MatchStage.WITH_SERVER_BASE);
        assertThat(ContractMatcher.endpoint(PAYMENTS, pay, List.of(endpoint("POST", "/payments", "a")), null)
            .stage()).isEqualTo(MatchStage.WITHOUT_SERVER_BASE);
        assertThat(ContractMatcher.endpoint(ORDERS, ORDERS.operations().getFirst(),
            List.of(endpoint("POST", "/", "a")), "/orders").stage()).isEqualTo(MatchStage.WITH_PATH_PREFIX);
        assertThat(ContractMatcher.endpoint(PAYMENTS, pay, List.of(endpoint("GENERATED", "/x", "pay")), null)
            .stage()).isEqualTo(MatchStage.OPERATION_ID);
        final OperationEndpoint ambiguous = ContractMatcher.endpoint(PAYMENTS, pay, List.of(
            endpoint("POST", "/api/payments", "a"), endpoint("POST", "/api/payments/", "b")), null);
        assertThat(ambiguous.ambiguous()).isTrue();
        assertThat(ambiguous.found()).isFalse();
        final OperationEndpoint none = ContractMatcher.endpoint(PAYMENTS, pay, List.of(), null);
        assertThat(none.ambiguous()).isFalse();
        assertThat(none.stage()).isNull();
    }

    @Test
    @DisplayName("finds the operation a call of a client makes")
    void shouldFindOperationOfCall() {
        assertThat(ContractMatcher.operation(PAYMENTS, "POST", "/api/payments", "x")).contains(pay);
        assertThat(ContractMatcher.operation(PAYMENTS, "POST", "https://pay.example.org/payments", "x"))
            .contains(pay);
        assertThat(ContractMatcher.operation(PAYMENTS, null, null, "pay")).contains(pay);
        assertThat(ContractMatcher.operation(PAYMENTS, "DELETE", "/payments", "x")).isEmpty();
    }

    @Test
    @DisplayName("names all operations a call fits in its first stage, so that the ambiguity can be reported")
    void shouldNameAmbiguousOperations() {
        final ApiSpecification twice = new ApiSpecification("Twice", "twice.yaml", List.of(
            new ApiOperation("Twice", "a", "GET", "/items/{id}"), new ApiOperation("Twice", "b", "GET",
                "/items/{key}")));

        assertThat(ContractMatcher.operation(twice, "GET", "/items/{itemId}", "x")).isEmpty();
        assertThat(ContractMatcher.operations(twice, "GET", "/items/{itemId}", "x")).extracting(ApiOperation::id)
            .hasSize(2);
        // the first stage that finds anything decides: the operationId is not asked once the path fits
        assertThat(ContractMatcher.operations(twice, "GET", "/items/{itemId}", "a")).hasSize(2);
        assertThat(ContractMatcher.operations(twice, "DELETE", "/items/1", "x")).isEmpty();
    }

    @Test
    @DisplayName("names stages, deviations and origins for the exports")
    void shouldNameForExports() {
        assertThat(MatchStage.WITH_PATH_PREFIX.label()).isEqualTo("withPathPrefix");
        assertThat(DeviationKind.CONSUMED_WITHOUT_CLIENT.label()).isEqualTo("consumedWithoutClient");
        assertThat(new ContractOrigin.Frontend("shop").type()).isEqualTo("frontend");
        assertThat(new UseVia.ProcessStep("order", "Task_1", "PaymentClient").shown()).isEqualTo("order / Task_1");
        assertThat(new UseVia.FrontendCall("shop").shown()).isEqualTo("shop");
        assertThat(new UseVia.Declaration().shown()).isEmpty();
        assertThat(PAYMENTS.withoutBase(pay)).isEqualTo("/payments");
        assertThat(ORDERS.withoutBase(ORDERS.operations().getFirst())).isEqualTo("/orders");
        assertThat(new ApiOperation("Orders", "x", "GET", "/o", List.of("order items")).taggedFor("OrderItemsApi"))
            .isTrue();
    }
}
