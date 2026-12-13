package de.kimmlingen.dddlens.worker.adapter.out.ui;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.kimmlingen.dddlens.worker.adapter.out.ui.RestClientProxy.WebUiException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DddlensUiAdapter")
class DddlensUiAdapterTest {

    private final List<String> requests = new CopyOnWriteArrayList<>();

    private final AtomicInteger sessions = new AtomicInteger();

    private HttpServer server;

    private DddlensUiAdapter adapter;

    private DddlensUiClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::answer);
        server.start();
        client = RestClientProxy.create(DddlensUiClient.class, URI.create("http://localhost:" + server.getAddress()
            .getPort() + "/"), Duration.ofSeconds(10));
        adapter = new DddlensUiAdapter(client);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    @DisplayName("reads workspace, tree, comparison and log over the queries")
    void shouldReadOverTheQueries() {
        assertThat(adapter.workspace().applications()).containsExactly("orders", "billing");
        assertThat(adapter.workspace().name()).isEqualTo("shop");
        assertThat(adapter.deploymentResources("prod env", "orders")).isEqualTo(3);
        assertThat(adapter.compareWithWorking("abc").differences()).isEqualTo(2);
        assertThat(adapter.serverLog()).isEqualTo("a\nb");

        assertThat(requests).contains("GET /api/query/status", "GET /api/query/deployment/prod%20env/orders",
            "GET /api/query/compare?from=abc&to=WORKING", "GET /api/query/log");
    }

    @Test
    @DisplayName("writes with the key of the session and fetches it again after a restart")
    void shouldWriteWithTheKeyOfTheSession() {
        assertThat(adapter.analyse("orders").finished()).isTrue();
        assertThat(adapter.render()).isEqualTo("run-7");
        sessions.incrementAndGet();
        assertThat(adapter.record("docs").commit()).isEqualTo("def");
        assertThat(adapter.analyse("broken").finished()).isFalse();

        assertThat(requests).filteredOn(request -> request.startsWith("GET /api/session")).hasSize(2);
        assertThat(requests).contains("POST /api/command/runs key-0 {\"record\":false,\"build\":false}",
            "POST /api/command/record key-1 {\"message\":\"docs\"}");
    }

    @Test
    @DisplayName("hands other errors of the server to the caller")
    void shouldPassOtherErrors() {
        assertThatThrownBy(() -> adapter.analyse("missing")).isInstanceOf(WebUiException.class)
            .satisfies(e -> assertThat(((WebUiException) e).status()).isEqualTo(404));
        assertThat(client.toString()).startsWith("DddlensUiClient@");
        assertThat(client).isEqualTo(client).hasSameHashCodeAs(client);
    }

    private void answer(final HttpExchange exchange) throws IOException {
        final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        final String key = exchange.getRequestHeaders().getFirst(DddlensUiClient.KEY);
        final String path = exchange.getRequestURI().getRawPath();
        final String query = exchange.getRequestURI().getRawQuery();
        requests.add(exchange.getRequestMethod() + " " + path + (query == null ? "" : "?" + query)
            + (key == null ? "" : " " + key) + (body.isEmpty() ? "" : " " + body));
        final String current = "key-" + sessions.get();
        if (exchange.getRequestMethod().equals("POST") && !current.equals(key)) {
            send(exchange, 403, "{}");
            return;
        }
        send(exchange, 200, switch (path) {
            case "/api/session" -> "{\"key\":\"" + current + "\"}";
            case "/api/query/status" -> "{\"open\":true,\"name\":\"shop\",\"applications\":[{\"ref\":{\"id\":"
                + "\"orders\"}},{\"ref\":{\"id\":\"billing\"}}]}";
            case "/api/query/deployment/prod%20env/orders" -> "{\"frames\":[{\"rows\":[{\"cards\":[{},{}]},"
                + "{\"cards\":[{}]}]}]}";
            case "/api/query/compare" -> "{\"from\":\"abc\",\"to\":\"WORKING\",\"differences\":[{},{}]}";
            case "/api/query/log" -> "{\"lines\":[\"a\",\"b\"]}";
            case "/api/command/apps/orders/analysis" -> "{\"run\":true,\"status\":\"OK\",\"finished\":\"2026\"}";
            case "/api/command/apps/broken/analysis" -> "{\"run\":true,\"status\":null,\"finished\":null}";
            case "/api/command/runs" -> "{\"id\":\"run-7\"}";
            case "/api/command/record" -> "{\"committed\":true,\"commit\":\"def\",\"reason\":null}";
            default -> null;
        });
    }

    private static void send(final HttpExchange exchange, final int status, final String body) throws IOException {
        final byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(body == null ? 404 : status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
