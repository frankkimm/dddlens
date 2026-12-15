package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractDeviation;
import de.kimmlingen.dddlens.domain.system.ContractOrigin;
import de.kimmlingen.dddlens.domain.system.ContractProvider;
import de.kimmlingen.dddlens.domain.system.ContractUser;
import de.kimmlingen.dddlens.domain.system.DeviationKind;
import de.kimmlingen.dddlens.domain.system.MatchStage;
import de.kimmlingen.dddlens.domain.system.OperationEndpoint;
import de.kimmlingen.dddlens.domain.system.UseVia;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Contracts of HTTP operations in the export of the system")
class ApiContractJsonTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final ApiOperation PAY = new ApiOperation("Payment API", "pay", "POST", "/api/payments");
    private static final ApiOperation GET = new ApiOperation("Payment API", "getPayment", "GET", "/api/payments/{id}");

    private static ApiContract contract() {
        final ApiSpecification spec = new ApiSpecification("Payment API", "specs/payment.yaml", List.of(PAY, GET),
            null, null, null, "/api");
        return new ApiContract(spec, List.of(new ContractOrigin.Workspace("payment"),
            new ContractOrigin.Consumed("order"), new ContractOrigin.Catalog("payment-api", "catalog-info.yaml"),
            new ContractOrigin.Frontend("shop")), List.of(new ContractProvider("payment", true, true, List.of(
                new OperationEndpoint(PAY, new ApiEndpoint("payment", "POST", "/payments",
                    "com.example.PaymentsController", "pay"), MatchStage.WITHOUT_SERVER_BASE),
                new OperationEndpoint(GET, null, MatchStage.WITH_SERVER_BASE)))), List.of(
                    new ContractUser("order", new UseVia.Client(TypeRef.of("com.example.PaymentClient")), true,
                        List.of(PAY)),
                    new ContractUser("order", new UseVia.ProcessStep("checkout", "Task_pay", "PaymentClient"), false,
                        List.of(PAY)),
                    new ContractUser("shop", new UseVia.FrontendCall("shop"), false, List.of(GET)),
                    new ContractUser("billing", new UseVia.Declaration(), true, List.of())), List.of(
                        new ContractDeviation(DeviationKind.CONSUMED_WITHOUT_CLIENT, "billing", "")));
    }

    @Test
    @DisplayName("writes origins, providers with the endpoints, users and deviations and reads them back")
    void shouldWriteAndReadContract() throws Exception {
        final JsonNode written = MAPPER.valueToTree(ApiContractJson.write(contract()));

        assertThat(written.path("name").asText()).isEqualTo("Payment API");
        assertThat(written.path("base").asText()).isEqualTo("/api");
        assertThat(written.path("origins").findValuesAsText("type")).containsExactly("catalog", "consumed",
            "frontend", "workspace");
        final JsonNode operation = written.path("providers").get(0).path("operations").get(0);
        assertThat(operation.path("stage").asText()).isEqualTo("withoutServerBase");
        assertThat(operation.path("endpoint").asText()).isEqualTo("com.example.PaymentsController#pay");
        assertThat(written.path("users").findValuesAsText("participant")).contains("order", "shop", "billing");
        assertThat(written.path("deviations").get(0).path("kind").asText()).isEqualTo("consumedWithoutClient");

        final ApiContract read = ApiContractJson.read(MAPPER.readTree(MAPPER.writeValueAsString(written)));
        assertThat(read.name()).isEqualTo("Payment API");
        assertThat(read.specification().base()).isEqualTo("/api");
        assertThat(read.specification().operations()).extracting(ApiOperation::id).containsExactly("pay",
            "getPayment");
        assertThat(read.origins()).isEqualTo(contract().origins());
        final ContractProvider provider = read.providers().getFirst();
        assertThat(provider.declared()).isTrue();
        assertThat(provider.covered()).isEqualTo(1);
        assertThat(provider.operations().get(0).endpoint().type()).isEqualTo("com.example.PaymentsController");
        assertThat(provider.operations().get(0).endpoint().path()).isEqualTo("/payments");
        assertThat(provider.operations().get(1).ambiguous()).isTrue();
        assertThat(read.users()).extracting(ContractUser::via).containsExactlyInAnyOrderElementsOf(contract()
            .users().stream().map(ContractUser::via).toList());
        assertThat(read.users()).filteredOn(user -> user.participant().equals("shop")).singleElement()
            .satisfies(user -> assertThat(user.operations()).extracting(ApiOperation::id).containsExactly(
                "getPayment"));
        assertThat(read.deviations()).isEqualTo(contract().deviations());
    }

    @Test
    @DisplayName("reads an entry of a later version without what it does not know")
    void shouldReadTolerantly() throws Exception {
        final ApiContract read = ApiContractJson.read(MAPPER.readTree("""
            {"name": "Orders", "operations": [{"operationId": "place", "method": "POST", "path": "/orders"}],
             "origins": [{"type": "registry"}], "providers": [{"application": "order", "operations": [
               {"operationId": "place", "method": "POST", "path": "/orders", "endpoint": "broken"}]}],
             "users": [{"participant": "x", "via": {"type": "telepathy"}}],
             "deviations": [{"kind": "somethingNew"}]}
            """));

        assertThat(read.specification().source()).isEqualTo("Orders");
        assertThat(read.origins()).isEmpty();
        assertThat(read.providers().getFirst().operations().getFirst().found()).isFalse();
        assertThat(read.users().getFirst().via()).isEqualTo(new UseVia.Declaration());
        assertThat(read.deviations()).isEmpty();
    }
}
