package de.kimmlingen.dddlens.adapter.in.web;

import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;
import io.javalin.http.staticfiles.Location;
import io.javalin.http.sse.SseClient;
import io.javalin.json.JavalinJackson;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The local HTTP server of the web UI: serves the browser application, the interface for it below {@code /api} and
 * the stream of events. Binds to the loopback address unless told otherwise.
 */
public final class UiServer implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(UiServer.class);

    /** Folder of the built browser application on the class path. */
    static final String WEB = "/web";

    /** Folder of the page shown when the jar was built without the browser application. */
    static final String PLACEHOLDER = "/web-placeholder";

    private final Javalin app;

    private final List<SseClient> clients = new CopyOnWriteArrayList<>();

    private final AccessGuard guard = new AccessGuard();

    private final RunRegistry runs;

    private final FullRuns fullRuns;

    private final CodeComparisons comparisons;

    private final String host;

    private final int port;

    /**
     * Creates the server; it starts with {@link #start()}.
     *
     * @param host     the address to bind to
     * @param port     the port, {@code 0} for any free one
     * @param useCases the use cases the interface calls
     */
    public UiServer(final String host, final int port, final UiUseCases useCases) {
        this(host, port, useCases, null);
    }

    /**
     * Creates the server with the log it shows; it starts with {@link #start()}.
     *
     * @param host     the address to bind to
     * @param port     the port, {@code 0} for any free one
     * @param useCases the use cases the interface calls
     * @param log      the log of the server; {@code null} for none
     */
    public UiServer(final String host, final int port, final UiUseCases useCases, final Path log) {
        this(host, port, useCases, log, null);
    }

    /**
     * Creates the server with the log it shows and the settings of this computer; it starts with {@link #start()}.
     *
     * @param host     the address to bind to
     * @param port     the port, {@code 0} for any free one
     * @param useCases the use cases the interface calls
     * @param log      the log of the server; {@code null} for none
     * @param machine  the central folder of dddlens on this computer; {@code null} if not offered
     */
    public UiServer(final String host, final int port, final UiUseCases useCases, final Path log,
            final ManageMachineUseCase machine) {
        this.host = Objects.requireNonNull(host, "host");
        this.port = port;
        this.fullRuns = new FullRuns(useCases, this::publish);
        this.comparisons = new CodeComparisons(useCases, this::publish);
        final QueryController queries = new QueryController(useCases, fullRuns, comparisons, log);
        this.runs = new RunRegistry(useCases, this::publish);
        final CommandController commands = new CommandController(useCases, runs, fullRuns, comparisons);
        final WorkspaceFiles files = new WorkspaceFiles(useCases);
        final String web = UiServer.class.getResource(WEB + "/index.html") != null ? WEB : PLACEHOLDER;
        this.app = Javalin.create(config -> {
            config.startup.showJavalinBanner = false;
            config.startup.showOldJavalinVersionWarning = false;
            config.jsonMapper(new JavalinJackson(mapper(), false));
            config.staticFiles.add(staticFiles -> {
                staticFiles.hostedPath = "/";
                staticFiles.directory = web;
                staticFiles.location = Location.CLASSPATH;
                // the builds are reproducible, so every jar gives index.html the same entity tag; without
                // no-store a browser would keep the page of an older jar, whose scripts no longer exist
                staticFiles.headers = Map.of("Cache-Control", "no-store");
            });
            config.routes.before("/api/*", guard::check);
            config.routes.get("/api/session", ctx -> ctx.json(Map.of("key", guard.key())));
            queries.register(config.routes);
            commands.register(config.routes);
            new MachineController(machine).register(config.routes);
            config.routes.get("/api/files/*", files::serve);
            config.routes.sse("/api/events", client -> {
                client.keepAlive();
                client.onClose(() -> clients.remove(client));
                clients.add(client);
                client.sendEvent("hello", "{}");
            });
            config.routes.exception(DddlensException.class, UiServer::problem);
            config.routes.exception(HttpResponseException.class, (e, ctx) -> problem(ctx, e.getStatus(),
                "HTTP-" + e.getStatus(), e.getMessage()));
            config.routes.exception(Exception.class, (e, ctx) -> {
                LOG.error("{} {} failed", ctx.method(), ctx.path(), e);
                problem(ctx, 500, "HTTP-500", String.valueOf(e.getMessage()));
            });
        });
    }

    private static ObjectMapper mapper() {
        final SimpleModule times = new SimpleModule();
        times.addSerializer(Instant.class, ToStringSerializer.instance);
        return new ObjectMapper().registerModule(times).disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    }

    private static void problem(final DddlensException exception, final Context ctx) {
        if (!DddlensException.UNKNOWN_REFERENCE.equals(exception.code())
            && !DddlensException.INVALID_INPUT.equals(exception.code())) {
            LOG.warn("{} {}: {} {}", ctx.method(), ctx.path(), exception.code(), exception.getMessage());
        }
        final int status = switch (exception.code()) {
            case DddlensException.UNKNOWN_REFERENCE -> 404;
            case DddlensException.INVALID_INPUT -> 400;
            case DddlensException.FILE_CHANGED -> 409;
            case DddlensException.INVALID_WORKSPACE, DddlensException.INVALID_CONFIGURATION -> 422;
            default -> 500;
        };
        problem(ctx, status, exception.code(), exception.getMessage());
    }

    private static void problem(final Context ctx, final int status, final String code, final String detail) {
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("status", status);
        body.put("detail", detail);
        ctx.status(status).json(body).contentType("application/problem+json");
    }

    /**
     * Starts the server.
     *
     * @return the port it listens on
     */
    public int start() {
        app.start(host, port);
        return app.port();
    }

    /**
     * Lists the routes of the interface, for the check against the contract.
     *
     * @return method and path of each route, e.g. {@code GET /api/query/system}
     */
    List<String> routes() {
        return app.unsafe.internalRouter.allHttpHandlers().stream()
            .filter(entry -> entry.endpoint.method == io.javalin.http.HandlerType.GET
                || entry.endpoint.method == io.javalin.http.HandlerType.POST)
            .map(entry -> entry.endpoint.method.name() + " " + entry.endpoint.path).sorted().toList();
    }

    /**
     * Prepares the previews of rules and parts of the open workspace in the background.
     */
    public void prepare() {
        runs.prepare();
    }

    /**
     * Sends an event to all open streams.
     *
     * @param name the name of the event
     * @param json the data as JSON
     */
    public void publish(final String name, final String json) {
        clients.forEach(client -> client.sendEvent(name, json));
    }

    /**
     * Stops the server and closes all streams.
     */
    @Override
    public void close() {
        runs.close();
        fullRuns.close();
        comparisons.close();
        clients.forEach(SseClient::close);
        app.stop();
    }
}
