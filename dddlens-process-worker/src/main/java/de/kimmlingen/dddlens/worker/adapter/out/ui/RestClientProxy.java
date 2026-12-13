package de.kimmlingen.dddlens.worker.adapter.out.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

/**
 * Implements a REST client interface declared with the annotations of Jakarta REST over the HTTP client of the JDK,
 * so that the worker needs no implementation of MicroProfile REST Client: GET and POST, path, query and header
 * parameters, at most one body as JSON, the answer as JSON tree.
 */
public final class RestClientProxy {

    private static final ObjectMapper JSON = new ObjectMapper();

    private RestClientProxy() {
    }

    /**
     * Creates a client.
     *
     * @param type    the interface of the client
     * @param baseUri address of the server
     * @param timeout how long one call may take
     * @param <T>     type of the client
     * @return the client
     */
    public static <T> T create(final Class<T> type, final URI baseUri, final Duration timeout) {
        Objects.requireNonNull(baseUri, "baseUri");
        final HttpClient http = HttpClient.newBuilder().connectTimeout(timeout).build();
        final String base = baseUri.toString().replaceAll("/+$", "");
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "equals" -> proxy == arguments[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> type.getSimpleName() + "@" + base;
                    };
                }
                return call(http, base, timeout, method, arguments == null ? new Object[0] : arguments);
            }));
    }

    private static JsonNode call(final HttpClient http, final String base, final Duration timeout,
            final Method method, final Object[] arguments) throws IOException, InterruptedException {
        String path = method.getAnnotation(Path.class).value();
        final StringBuilder query = new StringBuilder();
        final HttpRequest.Builder request = HttpRequest.newBuilder().timeout(timeout)
            .header("Accept", "application/json");
        Object body = null;
        final Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            final String value = arguments[i] == null ? null : arguments[i].toString();
            if (parameters[i].isAnnotationPresent(PathParam.class)) {
                path = path.replace("{" + parameters[i].getAnnotation(PathParam.class).value() + "}",
                    URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20"));
            } else if (parameters[i].isAnnotationPresent(QueryParam.class)) {
                query.append(query.isEmpty() ? '?' : '&').append(parameters[i].getAnnotation(QueryParam.class)
                    .value()).append('=').append(URLEncoder.encode(value, StandardCharsets.UTF_8));
            } else if (parameters[i].isAnnotationPresent(HeaderParam.class)) {
                request.header(parameters[i].getAnnotation(HeaderParam.class).value(), value);
            } else {
                body = arguments[i];
            }
        }
        request.uri(URI.create(base + path + query));
        if (method.isAnnotationPresent(POST.class)) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                body == null ? "{}" : JSON.writeValueAsString(body)));
        } else if (method.isAnnotationPresent(GET.class)) {
            request.GET();
        } else {
            throw new UnsupportedOperationException("Only GET and POST: " + method.getName());
        }
        final HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 300) {
            throw new WebUiException(response.statusCode(), method.getName() + ": " + response.body());
        }
        try {
            return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The server answered a call with an error.
     */
    public static final class WebUiException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final int status;

        /**
         * Creates the exception.
         *
         * @param status  the HTTP status
         * @param message the operation and the answer
         */
        public WebUiException(final int status, final String message) {
            super(status + " " + message);
            this.status = status;
        }

        /**
         * The HTTP status of the answer.
         *
         * @return the status
         */
        public int status() {
            return status;
        }
    }
}
