package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture.ClientFixtures;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import java.util.List;
import net.bytebuddy.description.type.TypeDescription;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HttpClients")
class HttpClientsTest {

    private static CodeTypes code;

    private static HttpClients clients;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        clients = new HttpClients(code, new WebEndpoints(code), new CallSiteCache(code));
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("reads name, address and path of a Feign client")
    void shouldReadFeignDeclaration() {
        final TypeDescription stock = type(ClientFixtures.StockClient.class);

        assertThat(HttpClients.feign(stock)).isTrue();
        assertThat(HttpClients.declaration(stock)).contains(new HttpClients.Declaration("stock", "http://stock:8080",
            "/stock"));
        assertThat(HttpClients.declaration(type(ClientFixtures.BillingClient.class)))
            .contains(new HttpClients.Declaration("billing", null, null));
        assertThat(texts(clients.feignOperations(stock, HttpClients.declaration(stock).orElseThrow())))
            .containsExactly("GET /stock/{item}", "POST /stock/reservations");
        assertThat(HttpClients.feign(type(ClientFixtures.TemplateCaller.class))).isFalse();
    }

    @Test
    @DisplayName("reads calls of RestTemplate with constant addresses in the method and in a field")
    void shouldReadRestTemplateCalls() {
        final ClientUse client = clients.programmatic(type(ClientFixtures.TemplateCaller.class)).orElseThrow();

        assertThat(client.style()).isEqualTo(ClientStyle.PROGRAMMATIC);
        assertThat(client.name()).isEqualTo("TemplateCaller");
        assertThat(client.target()).isEqualTo("http://routing.example.com/routes/{id}");
        assertThat(texts(client.operations())).containsExactly("GET /routes/{id}", "POST /api/shipments",
            "DELETE /routes/1");
        assertThat(client.operations()).extracting(Operation::name).containsExactly("route", "ship", "cancel");
    }

    @Test
    @DisplayName("joins the base address of a builder with the paths of fluent calls")
    void shouldReadFluentCalls() {
        final ClientUse client = clients.programmatic(type(ClientFixtures.FluentCaller.class)).orElseThrow();

        assertThat(client.target()).isEqualTo("http://catalogue:9000");
        assertThat(texts(client.operations())).containsExactly("GET /items/{id}", "GET /prices");
    }

    @Test
    @DisplayName("reads target and path of the client of Jakarta REST")
    void shouldReadJakartaCalls() {
        final ClientUse client = clients.programmatic(type(ClientFixtures.JakartaCaller.class)).orElseThrow();

        assertThat(client.target()).isEqualTo("http://weather.example.com/forecast");
        assertThat(texts(client.operations())).containsExactly("GET /forecast");
    }

    @Test
    @DisplayName("takes the configuration key of an address or leaves the target unknown")
    void shouldFallBackToConfigurationOrUnknown() {
        assertThat(clients.programmatic(type(ClientFixtures.ConfiguredCaller.class)).orElseThrow().target())
            .isEqualTo("${audit.url}");
        final ClientUse unknown = clients.programmatic(type(ClientFixtures.UnknownCaller.class)).orElseThrow();
        assertThat(unknown.target()).isNull();
        assertThat(unknown.operations()).isEmpty();
        assertThat(clients.programmatic(type(ClientFixtures.Quiet.class))).isEmpty();
        assertThat(clients.programmatic(type(ClientFixtures.StockClient.class))).isEmpty();
    }

    @Test
    @DisplayName("takes the path of an address without system, placeholder and query")
    void shouldReadPathOfAddress() {
        assertThat(HttpClients.path("http://host:8080/a/b?x=1")).isEqualTo("/a/b");
        assertThat(HttpClients.path("http://host:8080")).isEqualTo("/");
        assertThat(HttpClients.path("${base}/c")).isEqualTo("/c");
        assertThat(HttpClients.path("relative")).isEqualTo("/relative");
        assertThat(HttpClients.path(null)).isNull();
    }

    private static TypeDescription type(final Class<?> fixture) {
        return SystemFixtureTypes.type(code, fixture);
    }

    private static List<String> texts(final List<Operation> operations) {
        return operations.stream().map(operation -> operation.http().method() + " " + operation.http().path())
            .toList();
    }
}
