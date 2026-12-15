package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.ClientFixtures;
import de.kimmlingen.dddlens.adapter.out.java.api.ClientCalls;
import de.kimmlingen.dddlens.adapter.out.java.api.DeclaredClient;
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

    private static JavaTechnologies clients;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        clients = new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("reads name, address and path of a Feign client")
    void shouldReadFeignDeclaration() {
        final TypeDescription stock = type(ClientFixtures.StockClient.class);

        assertThat(clients.declared(stock)).isTrue();
        assertThat(clients.declaration(stock)).contains(new DeclaredClient("stock", "http://stock:8080",
            "/stock"));
        assertThat(clients.declaration(type(ClientFixtures.BillingClient.class)))
            .contains(new DeclaredClient("billing", null, null));
        assertThat(texts(clients.clientOperations(stock, clients.declaration(stock).orElseThrow().path())))
            .containsExactly("GET /stock/{item}", "POST /stock/reservations");
        assertThat(clients.declared(type(ClientFixtures.TemplateCaller.class))).isFalse();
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
        assertThat(clients.programmatic(type(ClientFixtures.ConstructorConfiguredCaller.class)).orElseThrow()
            .target()).isEqualTo("${partner.url}");
        final ClientUse unknown = clients.programmatic(type(ClientFixtures.UnknownCaller.class)).orElseThrow();
        assertThat(unknown.target()).isNull();
        assertThat(unknown.operations()).isEmpty();
        assertThat(clients.programmatic(type(ClientFixtures.Quiet.class))).isEmpty();
        assertThat(clients.programmatic(type(ClientFixtures.StockClient.class))).isEmpty();
    }

    @Test
    @DisplayName("reads the configuration key of a client described with the annotations of resources")
    void shouldReadConfigurationKeyOfRestClient() {
        final TypeDescription keyed = type(ClientFixtures.KeyedRestClient.class);

        assertThat(clients.restClient(keyed)).isTrue();
        assertThat(clients.restClientKey(keyed)).contains("ledger");
        assertThat(clients.restClientKey(type(ClientFixtures.PlainRestClient.class))).isEmpty();
        assertThat(clients.restClient(type(ClientFixtures.StockClient.class))).isFalse();
        assertThat(clients.restClientKey(type(ClientFixtures.StockClient.class))).isEmpty();
    }

    @Test
    @DisplayName("takes the interfaces a client extends outside the own code, but not those of the platform")
    void shouldTakeInterfacesOutsideTheOwnCode() {
        final TypeDescription client = type(ClientFixtures.GeneratedRestClient.class);

        assertThat(AdapterFactsReader.partnerInterfaces(code, client)).extracting(TypeDescription::getName)
            .containsExactly(ClientFixtures.GeneratedRestClient.class.getName(),
                "de.kimmlingen.dddlens.adapter.out.java.adaptermodel.generatedapi.ReportsApi");
    }

    @Test
    @DisplayName("takes the path of an address without system, placeholder and query")
    void shouldReadPathOfAddress() {
        assertThat(ClientCalls.path("http://host:8080/a/b?x=1")).isEqualTo("/a/b");
        assertThat(ClientCalls.path("http://host:8080")).isEqualTo("/");
        assertThat(ClientCalls.path("${base}/c")).isEqualTo("/c");
        assertThat(ClientCalls.path("relative")).isEqualTo("/relative");
        assertThat(ClientCalls.path(null)).isNull();
    }

    private static TypeDescription type(final Class<?> fixture) {
        return SystemFixtureTypes.type(code, fixture);
    }

    private static List<String> texts(final List<Operation> operations) {
        return operations.stream().map(operation -> operation.http().method() + " " + operation.http().path())
            .toList();
    }
}
