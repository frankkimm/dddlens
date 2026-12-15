package de.kimmlingen.dddlens.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.comparison.model.AnalysedState;
import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.model.view.ApplicationCard;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageResult;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceResult;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import de.kimmlingen.dddlens.application.workspace.model.StateCopy;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Interface of the web UI")
class UiApiTest {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final List<ViewQuery> queries = new ArrayList<>();
    private final List<ProcessSourceCommand> processSources = new ArrayList<>();
    private final List<ProcessMessageCommand> processMessages = new ArrayList<>();
    private final List<String> charts = new ArrayList<>();
    private final List<Path> opened = new ArrayList<>();
    private final List<CorrectionCommand> corrections = new ArrayList<>();
    private final List<RuleCommand> ruleCommands = new ArrayList<>();
    private final List<AccessCommand> accessCommands = new ArrayList<>();
    private final CountDownLatch running = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);

    private final List<RunWorkspaceCommand> runCommands = new CopyOnWriteArrayList<>();

    private Path log;

    private final List<CompareCodeStatesCommand> compareCommands = new CopyOnWriteArrayList<>();

    private final List<ClearCopiesUseCase.ClearCopiesCommand> clearCommands = new CopyOnWriteArrayList<>();
    private final List<QuickRunUseCase.Command> quickRuns = new CopyOnWriteArrayList<>();

    private final List<ManageMachineUseCase.Command> machineCommands = new CopyOnWriteArrayList<>();

    private final List<SettingsCommand> settingsCommands = new CopyOnWriteArrayList<>();

    private final List<LoadCodeStatesUseCase.CodeStatesQuery> stateQueries = new CopyOnWriteArrayList<>();

    private final List<CheckCodeStateUseCase.CheckStateQuery> checks = new CopyOnWriteArrayList<>();

    private final List<ChoosePathUseCase.ChoosePathQuery> pathQueries = new CopyOnWriteArrayList<>();

    @TempDir
    private Path workspace;

    /** An output folder the workspace names outside its own folder, e.g. in the build folder of the repository. */
    @TempDir
    private Path outside;

    private UiServer server;
    private String base;

    @BeforeEach
    void start() {
        final ApplicationCard card = new ApplicationCard(ElementRef.application("shop"), "1.0", "abc1234",
            Instant.parse("2026-11-20T08:00:00Z"), ApplicationCard.State.OK, null, null,
            new ApplicationCard.Metrics(3, 1, 0, 0, 0, 1));
        final UiUseCases useCases = new UiUseCases(query -> {
            queries.add(query);
            return switch (query) {
                case ViewQuery.Status ignored -> new View.Status(true, "ws", workspace.resolve("ws.yaml").toString(),
                    List.of(card), List.of(workspace.toString(), outside.toString()));
                case ViewQuery.Application q when q.application().equals("missing") -> throw new DddlensException(
                    DddlensException.UNKNOWN_REFERENCE, "Unknown application missing");
                case ViewQuery.System ignored -> throw new DddlensException(DddlensException.INVALID_WORKSPACE,
                    "No workspace is open");
                default -> new View.Search("x", List.of(new View.SearchGroup(ElementRef.Kind.APPLICATION,
                    List.of(new View.SearchHit(ElementRef.application("shop"), null)), 0, List.of())));
            };
        }, file -> {
            opened.add(file);
            return new View.Status(true, "ws", file.toString(), List.of(), List.of());
        }, (application, type) -> new ReadSourceFileUseCase.Source("Order.java", "class Order {}", 1),
            (application, type) -> new View.FixOptions(ElementRef.type(application, type), List.of(),
                List.of("ENTITY"), List.of(), List.of(new View.FieldRow("id", "java.lang.Long")), List.of(), List.of(),
                false, null, "dddlens.yaml", "f1"),
            command -> {
                corrections.add(command);
                return result(command);
            },
            command -> {
                corrections.add(command);
                if ("changed".equals(command.fingerprint())) {
                    throw new DddlensException(DddlensException.FILE_CHANGED, "Not saved: changed outside");
                }
                final CorrectionResult result = result(command);
                return new CorrectionResult(result.file(), "f2", result.rejection(), result.field(), result.excerpt(),
                    result.rejection() == null);
            },
            command -> {
                quickRuns.add(command);
                return new QuickRunUseCase.Result(command.application(), true, null, null, 0, 1, Duration.ofMillis(5));
            },
            application -> new View.Analysis(ElementRef.application(application), false, null, null, null, List.of(),
                List.of(), null),
            application -> new View.Analysis(ElementRef.application(application), true, "hexagonal", "COMPLETE", 0.9,
                List.of(), List.of(), Instant.parse("2026-11-20T09:00:00Z")),
            application -> new View.Configuration(ElementRef.application(application), "dddlens.yaml", "f1", null,
                List.of(), List.of(), List.of(), List.of()),
            command -> {
                ruleCommands.add(command);
                return ruleResult(command, false);
            },
            command -> {
                ruleCommands.add(command);
                return ruleResult(command, true);
            },
            command -> {
                runCommands.add(command);
                command.progress().applicationStarted("shop");
                command.progress().stepStarted("shop", WorkspaceProgress.Step.ANALYSIS);
                command.progress().stepProgress("shop", WorkspaceProgress.Step.ANALYSIS, 5, 10, "Order");
                running.countDown();
                try {
                    release.await();
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new WorkspaceResult(workspace.resolve("ws.yaml"), List.of(), null,
                    SystemResult.skippedForSelection());
            },
            (applications, successful, text) -> new RecordResult(true, "abc", "dddlens: shop @ 1.0",
                List.of("out/shop/model.json"), null, null),
            () -> settings("f1", true),
            command -> {
                settingsCommands.add(command);
                return settings("f2", command.quickRun());
            },
            application -> new View.PendingChanges(ElementRef.application(application), "dddlens.yaml", "/repo", true,
                List.of(new CorrectionResult.ExcerptLine(3, "  - { class: a.B, role: IGNORE }", "ADDED")), "f1"),
            (application, fingerprint) -> new View.PendingChanges(ElementRef.application(application),
                "dddlens.yaml", "/repo", false, List.of(), "f2"),
            (application, fingerprint, message) -> new RecordResult(true, "def", message == null
                ? "dddlens: configuration of " + application : message, List.of("dddlens.yaml"), null, null),
            (application, skip, limit) -> new View.History(application == null
                ? new ElementRef(ElementRef.Kind.SYSTEM, null, "system", "ws") : ElementRef.application(application),
                "/repo", null,
                List.of(new View.HistoryEntry("abc", Instant.EPOCH, "Ann", "first", "1.0.0", null, "old format")),
                skip == 0),
            (from, to) -> new View.Comparison(from, to, List.of(new View.Difference(ElementRef.application("shop"),
                "CHANGED", List.of("TYPES_CHANGED"), List.of(), List.of(), List.of()))),
            (application, from, to) -> new View.CodeChanges(from, to, List.of(new View.ProjectChanges(
                ElementRef.application("shop"), "/repo", "a1", "b2", null, List.of(new View.CodeCommit("b2",
                Instant.EPOCH, "Ann", "change")), false, List.of(new View.CodeFile("src/Order.java", 3, 1))))),
            (application, from, to, path) -> new View.CodeDiff(ElementRef.application(application), path,
                List.of(new CorrectionResult.ExcerptLine(1, "class Order {}", "ADDED"))),
            sources -> new Wizard.Inspection(sources.documentation(), true, true, null, "ws.yaml", false, List.of(),
                List.of()),
            (directory, command) -> new Wizard.BuildTest(true, 0, false, 1, List.of(command)),
            save -> new Wizard.Saved("ws.yaml", save.projects().stream().map(Wizard.Project::name).toList(),
                List.of(), save.createRepository()),
            (application, profile) -> new Wizard.Analysis(application, true, null, null, List.of(), profile, true,
                List.of(new Wizard.Assessment("hexagonal", 0.9)), 10, 1, "shop.yaml", null),
            (application, useCase, table) -> new View.AccessOptions(ElementRef.useCase(application, useCase), table,
                List.of(new View.AccessMethod("com.example.OrderPort.process", ElementRef.type(application,
                    "com.example.OrderPort"), "process", List.of(ElementRef.type(application,
                        "com.example.OrderAdapter")), "READ", null, null, "METHOD", List.of(table))),
                "dddlens.yaml", "f1"),
            command -> {
                accessCommands.add(command);
                return accessResult(command, false);
            },
            command -> {
                accessCommands.add(command);
                return accessResult(command, true);
            },
            command -> {
                compareCommands.add(command);
                final AnalysedState from = new AnalysedState("a".repeat(40),
                    workspace, workspace, false);
                final AnalysedState to = new AnalysedState("b".repeat(40),
                    workspace, workspace, true);
                return new CodeStatesDiff(command.application(), command.from(), command.to(), from, to, null);
            },
            command -> {
                clearCommands.add(command);
                final StateCopy kept = new StateCopy(workspace, "shop",
                    "a".repeat(40), 2048, Instant.parse("2026-11-20T09:00:00Z"));
                return new ClearedCopies(List.of(kept), List.of(), List.of(kept));
            },
            query -> {
                stateQueries.add(query);
                final CodeStates.CodeState head = new CodeStates.CodeState("bbbbbbbb", "b".repeat(40),
                    Instant.parse("2026-11-20T09:00:00Z"), "Neue Rollen", false);
                return new CodeStates("main", head, List.of(head), List.of(new CodeStates.CodeState("origin/feature/x",
                    "c".repeat(40), null, "Entwurf", true)), List.of());
            },
            query -> {
                checks.add(query);
                return "main".equals(query.state()) ? new CodeStates.Check(query.state(), new CodeStates.CodeState(
                    "aaaaaaaa", "a".repeat(40), null, "Erster Stand", false), null)
                    : new CodeStates.Check(query.state(), null, "Unknown state '" + query.state() + "'");
            },
            query -> {
                pathQueries.add(query);
                return query.kind() == PathKind.DIRECTORY ? Optional.of(workspace) : Optional.empty();
            },
            (workspaceFile, application) -> files(application),
            query -> {
                if (!query.name().equals("model.json")) {
                    throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "No file " + query.name());
                }
                return new ApplicationFiles.Content(files(query.application()).files().getLast(), "{}");
            },
            () -> true, command -> new OpenInIdeUseCase.Result(!"missing".equals(command.type()),
                "missing".equals(command.type()) ? null : "C:/idea/bin/idea64.exe", command.file() != null
                    ? command.file().repository() + "|" + command.file().ref() + "|" + command.file().path()
                    : "/src/Order.java", command.file() != null ? command.file().line() : 12));
        log = workspace.resolve("server.log");
        server = new UiServer("127.0.0.1", 0, useCases.withAddProcessSource(command -> {
            processSources.add(command);
            return new ProcessSourceResult(command.application(), List.of("models"));
        }).withAssignProcessMessage(command -> {
            processMessages.add(command);
            return new ProcessMessageResult(command.application(), "dddlens.yaml", List.of(command.message() + " → "
                + command.channel()));
        }).withFetchChartDependencies((repository, ref, path) -> {
            charts.add(repository + "|" + ref + "|" + path);
            return path.startsWith("charts/") ? DependencyBuild.built()
                : DependencyBuild.failed(DependencyBuild.Outcome.UNAUTHORIZED, "401 Unauthorized");
        }), log, command -> {
            machineCommands.add(command);
            return new ManageMachineUseCase.Result(new MachineSettings(null, null, null, command.mavenRepository(),
                command.home()), new MachineFolder(Path.of("/home/u/.dddlens"), "default",
                Path.of("/home/u/.dddlens/cache"), 2048, Path.of("/home/u/.m2/repository"),
                new StartScripts(Path.of("/home/u/.dddlens/bin"),
                    command.action() == ManageMachineUseCase.Action.INSTALL_SCRIPTS
                        ? List.of(Path.of("/home/u/.dddlens/bin/dddlens")) : List.of(),
                    command.action() == ManageMachineUseCase.Action.INSTALL_SCRIPTS
                        ? List.of(Path.of("/home/u/.dddlens/bin/dddlens-ui")) : List.of(), "export PATH", false)));
        });
        base = "http://127.0.0.1:" + server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    @DisplayName("answers the views as JSON with times as text")
    void shouldAnswerTheViews() throws Exception {
        final HttpResponse<String> status = get("/api/query/status");

        assertThat(status.statusCode()).isEqualTo(200);
        final JsonNode body = json.readTree(status.body());
        assertThat(body.path("applications").get(0).path("lastRun").asText()).isEqualTo("2026-11-20T08:00:00Z");
        assertThat(body.path("applications").get(0).path("metrics").path("withoutRole").asInt()).isOne();
        assertThat(json.readTree(get("/api/query/apps/shop/types/com.example.Order/source").body())
            .path("text").asText()).isEqualTo("class Order {}");
    }

    @Test
    @DisplayName("passes every part of the address to the use case")
    void shouldPassTheQueries() throws Exception {
        get("/api/query/system");
        get("/api/query/search?q=ord");
        get("/api/query/search?q=ord&all=true");
        get("/api/query/apps/shop");
        get("/api/query/apps/shop/types?q=ord&role=ENTITY&source=YAML_RULE&layer=Domain&part=Sales&noRole=true");
        get("/api/query/apps/shop/types/com.example.Order");
        get("/api/query/apps/shop/parts/Sales");
        get("/api/query/apps/shop/use-cases/com.example.PlaceOrderUseCase");
        get("/api/query/apps/shop/interfaces/com.example.OrdersApi");
        get("/api/query/reach/table/orders");
        get("/api/query/reach/channel/orders.placed");
        get("/api/query/reach/external/bank");
        get("/api/query/apps/shop/processes");
        get("/api/query/apps/shop/processes/returns@2");
        get("/api/query/apps/shop/processes/returns/model");
        get("/api/query/system/processes");

        assertThat(queries).containsExactly(new ViewQuery.System(), new ViewQuery.Search("ord"),
            new ViewQuery.Search("ord", true),
            new ViewQuery.Application("shop"),
            new ViewQuery.Types("shop", "ord", "ENTITY", "YAML_RULE", "Domain", "Sales", true),
            new ViewQuery.Type("shop", "com.example.Order"), new ViewQuery.Part("shop", "Sales"),
            new ViewQuery.UseCase("shop", "com.example.PlaceOrderUseCase"),
            new ViewQuery.Interface("shop", "com.example.OrdersApi"),
            new ViewQuery.Reach(ElementRef.Kind.TABLE, "orders"),
            new ViewQuery.Reach(ElementRef.Kind.CHANNEL, "orders.placed"),
            new ViewQuery.Reach(ElementRef.Kind.EXTERNAL, "bank"), new ViewQuery.Processes("shop"),
            new ViewQuery.Process("shop", "returns@2"), new ViewQuery.ProcessModel("shop", "returns"),
            new ViewQuery.ProcessMap());
    }

    @Test
    @DisplayName("maps problems to status codes with a problem document")
    void shouldMapProblems() throws Exception {
        final HttpResponse<String> missing = get("/api/query/apps/missing");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.headers().firstValue("content-type").orElseThrow()).startsWith("application/problem+json");
        assertThat(json.readTree(missing.body()).path("code").asText()).isEqualTo("DDDLENS-007");

        assertThat(get("/api/query/system").statusCode()).isEqualTo(422);
        assertThat(get("/api/query/reach/planet/mars").statusCode()).isEqualTo(400);
        assertThat(get("/api/nothing").statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("adds a source of process models and rejects a source of several forms")
    void shouldAddProcessSources() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final HttpResponse<String> added = post("/api/command/workspace/processes",
            "{\"application\":\"shop\",\"repository\":\"https://git.example.com/m.git\",\"commit\":\"v2\"}", key,
            null);
        assertThat(added.statusCode()).isEqualTo(200);
        assertThat(json.readTree(added.body()).path("sources").get(0).asText()).isEqualTo("models");
        assertThat(processSources).containsExactly(new ProcessSourceCommand("shop", null,
            "https://git.example.com/m.git", "v2", null, null));
        assertThat(post("/api/command/workspace/processes", "{\"application\":\"shop\",\"path\":\"m\","
            + "\"artifact\":\"a:b:1\"}", key, null).statusCode()).isEqualTo(400);
        assertThat(post("/api/command/workspace/processes", "{\"path\":\"m\"}", key, null).statusCode())
            .isEqualTo(400);
    }

    @Test
    @DisplayName("lädt die Unter-Charts eines Charts nach und meldet den Grund als Antwort, nicht als Fehler")
    void shouldFetchChartDependencies() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final HttpResponse<String> built = post("/api/command/deployment/charts/dependencies",
            "{\"repository\":\"../deploy\",\"ref\":\"main\",\"path\":\"charts/order\"}", key, null);
        final HttpResponse<String> denied = post("/api/command/deployment/charts/dependencies",
            "{\"repository\":\"../deploy\",\"ref\":null,\"path\":\"order\"}", key, null);

        assertThat(built.statusCode()).isEqualTo(200);
        assertThat(json.readTree(built.body()).path("outcome").asText()).isEqualTo("BUILT");
        assertThat(denied.statusCode()).isEqualTo(200);
        assertThat(json.readTree(denied.body()).path("outcome").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(json.readTree(denied.body()).path("message").asText()).isEqualTo("401 Unauthorized");
        assertThat(charts).containsExactly("../deploy|main|charts/order", "../deploy|null|order");
        assertThat(post("/api/command/deployment/charts/dependencies", "{\"repository\":\"../deploy\"}", key,
            null).statusCode()).isEqualTo(400);
        assertThat(post("/api/command/deployment/charts/dependencies", "{\"repository\":\"a\",\"path\":\"b\"}",
            null, null).statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("assigns a message of a process to a channel and rejects an assignment without a single target")
    void shouldAssignProcessMessages() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final HttpResponse<String> assigned = post("/api/command/workspace/process-messages",
            "{\"application\":\"shop\",\"message\":\"order.paid\",\"channel\":\"payments\"}", key, null);
        assertThat(assigned.statusCode()).isEqualTo(200);
        assertThat(json.readTree(assigned.body()).path("messages").get(0).asText()).isEqualTo("order.paid → payments");
        assertThat(processMessages).containsExactly(new ProcessMessageCommand("shop", "order.paid", "payments", null));
        assertThat(post("/api/command/workspace/process-messages", "{\"application\":\"shop\",\"message\":\"m\","
            + "\"channel\":\"a\",\"contract\":\"b.yaml#c\"}", key, null).statusCode()).isEqualTo(400);
        assertThat(post("/api/command/workspace/process-messages", "{\"application\":\"shop\",\"message\":\"m\"}",
            null, null).statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("lets writing calls through only with the key of this start and from the own origin")
    void shouldGuardWritingCalls() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        final String body = "{\"path\":\"" + workspace.resolve("ws.yaml").toString().replace("\\", "\\\\") + "\"}";

        assertThat(post("/api/command/workspace/open", body, null, null).statusCode()).isEqualTo(403);
        assertThat(post("/api/command/workspace/open", body, "wrong", null).statusCode()).isEqualTo(403);
        assertThat(post("/api/command/workspace/open", body, key, "http://evil.example").statusCode()).isEqualTo(403);
        assertThat(get("/api/session", "http://evil.example").statusCode()).isEqualTo(403);
        assertThat(post("/api/command/workspace/open", "{\"path\":\" \"}", key, null).statusCode()).isEqualTo(400);

        final HttpResponse<String> ok = post("/api/command/workspace/open", body, key, base);

        assertThat(ok.statusCode()).isEqualTo(200);
        assertThat(opened).containsExactly(workspace.resolve("ws.yaml"));
    }

    private static CorrectionResult accessResult(final AccessCommand command, final boolean save) {
        if ("other".equals(command.method())) {
            return new CorrectionResult("dddlens.yaml", "f1", "ACCESS_NOT_REACHED", "method", List.of(), false);
        }
        return new CorrectionResult("dddlens.yaml", save ? "f2" : "f1", null, null, List.of(
            new CorrectionResult.ExcerptLine(4, "      - { method: " + command.method() + ", access: write }",
                "ADDED")), save);
    }

    @Test
    @DisplayName("loads the methods of a table, previews and saves its access, rejects with the reason and runs quickly")
    void shouldSetTheAccessOfATable() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        final JsonNode options = json.readTree(get("/api/query/apps/shop/use-cases/com.example.PlaceOrder/access"
            + "?table=orders").body());
        assertThat(options.path("table").asText()).isEqualTo("orders");
        assertThat(options.path("methods").get(0).path("target").asText()).isEqualTo("METHOD");
        assertThat(get("/api/query/apps/shop/use-cases/com.example.PlaceOrder/access").statusCode()).isEqualTo(400);

        final String body = "{\"useCase\":\"com.example.PlaceOrder\",\"method\":\"com.example.OrderPort.process\","
            + "\"table\":\"orders\",\"access\":\"write\"";
        final HttpResponse<String> preview = post("/api/query/apps/shop/access/preview", body + "}", key, null);
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(accessCommands.getFirst()).isEqualTo(new AccessCommand("shop", "com.example.PlaceOrder",
            "com.example.OrderPort.process", "orders", "write", null));

        final HttpResponse<String> saved = post("/api/command/apps/shop/access", body + ",\"fingerprint\":\"f1\"}",
            key, null);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(json.readTree(saved.body()).path("fingerprint").asText()).isEqualTo("f2");
        waitFor(() -> quickRuns.size() == 1);

        final HttpResponse<String> rejected = post("/api/command/apps/shop/access", "{\"useCase\":\"a.B\","
            + "\"method\":\"other\",\"table\":\"orders\",\"access\":null}", key, null);
        assertThat(rejected.statusCode()).isEqualTo(400);
        assertThat(json.readTree(rejected.body()).path("code").asText()).isEqualTo("ACCESS_NOT_REACHED");
        assertThat(post("/api/command/apps/shop/access", "{\"method\":\"x\"}", key, null).statusCode())
            .isEqualTo(400);
    }

    @Test
    @DisplayName("previews and saves corrections, rejects with the reason, reports conflicts and runs quickly")
    void shouldCorrectAType() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        assertThat(json.readTree(get("/api/query/apps/shop/types/com.example.Order/fix").body()).path("fingerprint")
            .asText()).isEqualTo("f1");

        final HttpResponse<String> preview = post("/api/query/apps/shop/corrections/preview",
            "{\"kind\":\"assign_role\",\"type\":\"com.example.Order\",\"roles\":[\"ENTITY\"],"
                + "\"details\":{\"identity\":\"id\"}}", key, null);
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(json.readTree(preview.body()).path("excerpt").get(0).path("kind").asText()).isEqualTo("ADDED");
        assertThat(corrections.getFirst()).isEqualTo(new CorrectionCommand("shop", CorrectionCommand.Kind.ASSIGN_ROLE,
            "com.example.Order", List.of("ENTITY"), Map.of("identity", "id"), null, null, false));

        final HttpResponse<String> saved = post("/api/command/apps/shop/corrections",
            "{\"kind\":\"EXCLUDE\",\"type\":\"com.example.Order\",\"fingerprint\":\"f1\",\"adopted\":true}", key,
            null);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(json.readTree(saved.body()).path("fingerprint").asText()).isEqualTo("f2");
        waitFor(() -> quickRuns.size() == 1);
        assertThat(quickRuns.getFirst().application()).isEqualTo("shop");

        final HttpResponse<String> rejected = post("/api/command/apps/shop/corrections",
            "{\"kind\":\"ASSIGN_ROLE\",\"type\":\"com.example.Order\",\"roles\":[\"CODE\"]}", key, null);
        assertThat(rejected.statusCode()).isEqualTo(400);
        assertThat(json.readTree(rejected.body()).path("code").asText()).isEqualTo("CODE_ROLE");
        assertThat(json.readTree(rejected.body()).path("field").asText()).isEqualTo("role");

        assertThat(post("/api/command/apps/shop/corrections", "{\"kind\":\"EXCLUDE\",\"type\":\"a.B\","
            + "\"fingerprint\":\"changed\"}", key, null).statusCode()).isEqualTo(409);
        assertThat(post("/api/command/apps/shop/corrections", "{\"kind\":\"WHAT\",\"type\":\"a.B\"}", key, null)
            .statusCode()).isEqualTo(400);
        assertThat(post("/api/command/apps/shop/corrections", "{\"kind\":\"EXCLUDE\"}", key, null).statusCode())
            .isEqualTo(400);
        assertThat(post("/api/command/apps/shop/quick-run", "", key, null).statusCode()).isEqualTo(202);
    }

    @Test
    @DisplayName("loads the configuration, previews and saves rules, rejects with the reason and runs quickly")
    void shouldChangeRules() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        assertThat(json.readTree(get("/api/query/apps/shop/configuration").body()).path("fingerprint").asText())
            .isEqualTo("f1");

        final String rule = "{\"kind\":\"add_rule\",\"rule\":{\"id\":\"events\",\"pattern\":\"domain\","
            + "\"roles\":[\"DOMAIN_EVENT\"],\"priority\":5}}";
        final HttpResponse<String> preview = post("/api/query/apps/shop/rules/preview", rule, key, null);
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(json.readTree(preview.body()).path("hits").get(0).path("id").asText()).isEqualTo("a.B");
        assertThat(ruleCommands.getFirst()).isEqualTo(new RuleCommand("shop", RuleCommand.Kind.ADD_RULE, 0,
            new RuleCommand.Rule("events", "domain", null, null, null, List.of("DOMAIN_EVENT"), 5, false, false), null,
            null, null, false));

        final HttpResponse<String> saved = post("/api/command/apps/shop/rules", "{\"kind\":\"REMOVE_PART\","
            + "\"part\":\"Sales\",\"fingerprint\":\"f1\"}", key, null);
        assertThat(saved.statusCode()).isEqualTo(200);
        waitFor(() -> quickRuns.size() == 1);

        final HttpResponse<String> rejected = post("/api/command/apps/shop/rules", "{\"kind\":\"REMOVE_PART\","
            + "\"part\":\"Used\"}", key, null);
        assertThat(rejected.statusCode()).isEqualTo(400);
        assertThat(json.readTree(rejected.body()).path("code").asText()).isEqualTo("PART_IN_USE");
        assertThat(post("/api/command/apps/shop/rules", "{\"kind\":\"WHAT\"}", key, null).statusCode())
            .isEqualTo(400);
        assertThat(post("/api/command/apps/shop/rules", "{}", key, null).statusCode()).isEqualTo(400);
    }

    @Test
    @DisplayName("starts one full run at a time, cancels it and answers its state")
    void shouldRunFully() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        assertThat(get("/api/query/runs/current").statusCode()).isEqualTo(204);

        final HttpResponse<String> started = post("/api/command/runs", "{\"applications\":[],\"record\":true}", key,
            null);
        assertThat(started.statusCode()).isEqualTo(202);
        final String id = json.readTree(started.body()).path("id").asText();
        running.await();
        assertThat(post("/api/command/runs", "{}", key, null).statusCode()).isEqualTo(409);
        final JsonNode current = json.readTree(get("/api/query/runs/current").body());
        assertThat(current.path("running").asBoolean()).isTrue();
        assertThat(current.path("images").asBoolean()).isTrue();
        final JsonNode shop = current.path("applications").get(0);
        assertThat(shop.path("step").asText()).isEqualTo("ANALYSIS");
        assertThat(shop.path("started").isNull()).isFalse();
        assertThat(shop.path("phases").get(0).path("step").asText()).isEqualTo("ANALYSIS");
        assertThat(shop.path("phases").get(0).path("finished").isNull()).isTrue();
        assertThat(shop.path("done").asInt()).isEqualTo(5);
        assertThat(shop.path("total").asInt()).isEqualTo(10);
        assertThat(shop.path("item").asText()).isEqualTo("Order");

        assertThat(post("/api/command/runs/" + id + "/cancel", "", key, null).statusCode()).isEqualTo(202);
        release.countDown();
        waitFor(() -> {
            try {
                return !json.readTree(get("/api/query/runs/current").body()).path("running").asBoolean();
            } catch (final IOException | InterruptedException e) {
                return false;
            }
        });
        assertThat(json.readTree(get("/api/query/runs/current").body()).path("result").asText()).isEqualTo("cancelled");
        assertThat(post("/api/command/runs/" + id + "/cancel", "", key, null).statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("compares two states of the code in the background and lists and clears the copies")
    void shouldCompareCodeStatesAndClearCopies() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        assertThat(get("/api/query/code-comparisons/current").statusCode()).isEqualTo(204);

        final HttpResponse<String> started = post("/api/command/code-comparisons",
            "{\"application\":\"shop\",\"from\":\"main\",\"to\":\"feature/x\",\"build\":false,\"source\":\"sources\"}",
            key, null);
        assertThat(started.statusCode()).isEqualTo(202);
        waitFor(() -> {
            try {
                return "success".equals(json.readTree(get("/api/query/code-comparisons/current").body())
                    .path("result").asText());
            } catch (final IOException | InterruptedException e) {
                return false;
            }
        });
        final var current = json.readTree(get("/api/query/code-comparisons/current").body());
        assertThat(current.path("startedAt").asText()).isNotBlank();
        assertThat(current.path("finishedAt").asText()).isNotBlank();
        assertThat(current.path("states").isArray()).isTrue();
        assertThat(current.path("fromState").asText()).isEqualTo("code:shop:" + "a".repeat(40));
        assertThat(current.path("toState").asText()).isEqualTo("code:shop:" + "b".repeat(40));
        assertThat(compareCommands).singleElement().satisfies(command -> {
            assertThat(command.from()).isEqualTo("main");
            assertThat(command.to()).isEqualTo("feature/x");
            assertThat(command.options().source()).isEqualTo(SourceSelection.SOURCES);
        });
        assertThat(post("/api/command/code-comparisons", "{\"application\":\"shop\"}", key, null).statusCode())
            .isEqualTo(400);

        final var copies = json.readTree(get("/api/query/copies").body());
        assertThat(copies.path("copies").get(0).path("fixed").asBoolean()).isTrue();
        assertThat(post("/api/command/copies/clear", "{}", key, null).statusCode()).isEqualTo(200);
        assertThat(clearCommands).extracting(ClearCopiesUseCase.ClearCopiesCommand::dryRun).containsExactly(true,
            false);
    }

    @Test
    @DisplayName("lists the states of the code to choose from and checks a state as typed")
    void shouldListAndCheckCodeStates() throws Exception {
        final JsonNode states = json.readTree(get("/api/query/apps/shop/code-states").body());
        assertThat(states.path("branch").asText()).isEqualTo("main");
        assertThat(states.path("head").path("time").asText()).isEqualTo("2026-11-20T09:00:00Z");
        assertThat(states.path("commits").get(0).path("subject").asText()).isEqualTo("Neue Rollen");
        assertThat(states.path("branches").get(0).path("remote").asBoolean()).isTrue();
        assertThat(stateQueries).singleElement().satisfies(query -> {
            assertThat(query.application()).isEqualTo("shop");
            assertThat(query.workspaceFile()).isEqualTo(workspace.resolve("ws.yaml").toAbsolutePath().normalize());
        });

        final JsonNode known = json.readTree(get("/api/query/apps/shop/code-states/check?state=main").body());
        assertThat(known.path("found").path("commit").asText()).isEqualTo("a".repeat(40));
        assertThat(known.path("problem").isNull()).isTrue();
        final JsonNode unknown = json.readTree(get("/api/query/apps/shop/code-states/check?state=gibt-es-nicht").body());
        assertThat(unknown.path("found").isNull()).isTrue();
        assertThat(unknown.path("problem").asText()).contains("gibt-es-nicht");
    }

    @Test
    @DisplayName("opens the dialog of the system for a folder or a file and tells whether it can")
    void shouldChoosePath() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        assertThat(json.readTree(get("/api/query/path-dialog").body()).path("available").asBoolean()).isTrue();

        final HttpResponse<String> folder = post("/api/command/path-dialog",
            "{\"kind\":\"directory\",\"title\":\"Projekt\",\"start\":\"x\"}", key, null);
        final HttpResponse<String> file = post("/api/command/path-dialog", "{\"kind\":\"yaml\"}", key, null);

        assertThat(json.readTree(folder.body()).path("path").asText()).isEqualTo(workspace.toString());
        assertThat(json.readTree(file.body()).path("path").isNull()).isTrue();
        assertThat(pathQueries).extracting(ChoosePathUseCase.ChoosePathQuery::kind)
            .containsExactly(PathKind.DIRECTORY, PathKind.YAML_FILE);
        assertThat(pathQueries.getFirst().start()).isEqualTo(Path.of("x"));
        assertThat(post("/api/command/path-dialog", "{\"kind\":\"other\"}", key, null).statusCode())
            .isEqualTo(400);
        assertThat(post("/api/command/path-dialog", "{\"kind\":\"yaml\"}", null, null).statusCode())
            .isEqualTo(403);
    }

    @Test
    @DisplayName("lists the files of an application and reads only a listed one")
    void shouldListAndReadApplicationFiles() throws Exception {
        final JsonNode files = json.readTree(get("/api/query/apps/shop/files").body());
        assertThat(files.path("files").get(0).path("kind").asText()).isEqualTo("configuration");
        assertThat(files.path("files").get(0).path("modified").isNull()).isTrue();
        assertThat(files.path("files").get(1).path("modified").asText()).isEqualTo("2026-11-20T09:00:00Z");

        final JsonNode model = json.readTree(get("/api/query/apps/shop/files/model.json").body());
        assertThat(model.path("content").asText()).isEqualTo("{}");
        assertThat(model.path("kind").asText()).isEqualTo("output");
        assertThat(get("/api/query/apps/shop/files/secret.txt").statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("läuft ohne Build aus den Klassen, aus den Quellen oder aus der Quelle der Workspace-Datei")
    void shouldRunTheChosenWay() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();
        release.countDown();

        final HttpResponse<String> sources = post("/api/command/runs",
            "{\"applications\":[],\"build\":false,\"source\":\"sources\"}", key, null);
        assertThat(json.readTree(sources.body()).path("source").asText()).isEqualTo("sources");
        assertThat(json.readTree(sources.body()).path("build").asBoolean()).isFalse();
        waitFor(() -> runCommands.size() == 1 && finished());
        final HttpResponse<String> classes = post("/api/command/runs",
            "{\"applications\":[],\"build\":false,\"source\":\"classes\"}", key, null);
        assertThat(json.readTree(classes.body()).path("source").asText()).isEqualTo("classes");
        waitFor(() -> runCommands.size() == 2 && finished());
        final HttpResponse<String> workspace = post("/api/command/runs", "{\"applications\":[],\"build\":false}",
            key, null);
        assertThat(json.readTree(workspace.body()).path("source").isNull()).isTrue();
        assertThat(json.readTree(workspace.body()).path("build").asBoolean()).isFalse();
        waitFor(() -> runCommands.size() == 3 && finished());
        final HttpResponse<String> built = post("/api/command/runs", "{\"applications\":[]}", key, null);
        assertThat(json.readTree(built.body()).path("source").isNull()).isTrue();
        waitFor(() -> runCommands.size() == 4 && finished());
        final HttpResponse<String> withoutImages = post("/api/command/runs",
            "{\"applications\":[],\"build\":false,\"images\":false}", key, null);
        assertThat(json.readTree(withoutImages.body()).path("images").asBoolean()).isFalse();
        waitFor(() -> runCommands.size() == 5);

        assertThat(runCommands).extracting(command -> command.options().source(), command -> command.options()
            .skipBuilds(), command -> command.options().images()).containsExactly(
                tuple(SourceSelection.SOURCES, true, true), tuple(SourceSelection.CLASSES, true, true),
                tuple(null, true, true), tuple(null, false, true), tuple(null, true, false));
    }

    @Test
    @DisplayName("öffnet die Quelle eines Typs in der IDE und sagt, wenn kein Programm gefunden wurde")
    void shouldOpenTheSourceInTheIde() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final JsonNode opened = json.readTree(post("/api/command/apps/shop/types/com.example.Order/open",
            "{\"ide\":\"idea\"}", key, null).body());
        assertThat(opened.path("opened").asBoolean()).isTrue();
        assertThat(opened.path("ide").asText()).isEqualTo("IntelliJ IDEA");
        assertThat(opened.path("line").asInt()).isEqualTo(12);
        final JsonNode missing = json.readTree(post("/api/command/apps/shop/types/missing/open",
            "{\"ide\":\"vscode\"}", key, null).body());
        assertThat(missing.path("opened").asBoolean()).isFalse();
        assertThat(missing.path("program").isNull()).isTrue();
        assertThat(post("/api/command/apps/shop/types/com.example.Order/open", "{\"ide\":\"file\"}", key, null)
            .statusCode()).isEqualTo(400);
    }

    @Test
    @DisplayName("öffnet eine Datei einer Kopie der Auslieferungen in der IDE an ihrer Zeile")
    void shouldOpenAFileOfTheDeliveriesInTheIde() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final JsonNode opened = json.readTree(post("/api/command/deployment/sources/open",
            "{\"ide\":\"idea\",\"repository\":\"https://git.example.com/shop.git\",\"ref\":\"main\","
                + "\"path\":\"charts/order/values.yaml\",\"line\":7}", key, null).body());
        assertThat(opened.path("opened").asBoolean()).isTrue();
        assertThat(opened.path("file").asText()).isEqualTo("https://git.example.com/shop.git|main|"
            + "charts/order/values.yaml");
        assertThat(opened.path("line").asInt()).isEqualTo(7);
        assertThat(post("/api/command/deployment/sources/open", "{\"ide\":\"idea\",\"repository\":\"r\"}", key,
            null).statusCode()).isEqualTo(400);
        assertThat(post("/api/command/deployment/sources/open", "{\"ide\":\"idea\",\"repository\":\"r\","
            + "\"path\":\"a.yaml\"}", null, null).statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("zeigt das Ende des Logs des Servers")
    void shouldShowTheEndOfTheLog() throws Exception {
        Files.writeString(log, "first\nsecond\n");

        final JsonNode shown = json.readTree(get("/api/query/log").body());

        assertThat(shown.path("file").asText()).isEqualTo(log.toString());
        assertThat(shown.path("lines")).extracting(JsonNode::asText).containsExactly("first", "second");
        assertThat(shown.path("limit").asInt()).isEqualTo(ServerLog.TAIL);
    }

    private boolean finished() {
        try {
            return !json.readTree(get("/api/query/runs/current").body()).path("running").asBoolean();
        } catch (final IOException | InterruptedException e) {
            return false;
        }
    }

    @Test
    @DisplayName("records the state, reads and writes the settings and shows and discards open changes")
    void shouldRecordAndSet() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        assertThat(json.readTree(post("/api/command/record", "{\"applications\":[\"shop\"]}", key, null).body())
            .path("commit").asText()).isEqualTo("abc");
        assertThat(json.readTree(get("/api/query/settings").body()).path("fingerprint").asText()).isEqualTo("f1");
        assertThat(json.readTree(post("/api/command/settings", "{\"recording\":false,\"quickRun\":false,"
            + "\"fingerprint\":\"f1\"}", key, null).body()).path("quickRun").asBoolean()).isFalse();
        assertThat(json.readTree(post("/api/command/settings", "{\"recording\":true,\"quickRun\":true,"
            + "\"checkouts\":\"../kopien\"}", key, null).body()).path("checkouts").asText()).endsWith("repositories");
        assertThat(settingsCommands).extracting(SettingsCommand::checkouts).containsExactly(null, "../kopien");
        assertThat(json.readTree(get("/api/query/apps/shop/changes").body()).path("changed").asBoolean()).isTrue();
        assertThat(json.readTree(post("/api/command/apps/shop/changes/discard", "{\"fingerprint\":\"f1\"}", key,
            null).body()).path("changed").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("shows the central folder of the computer, keeps its settings, empties the cache and writes scripts")
    void shouldManageTheMachine() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        final JsonNode shown = json.readTree(get("/api/query/machine").body());
        assertThat(shown.path("home").asText()).endsWith(".dddlens");
        assertThat(shown.path("homeOrigin").asText()).isEqualTo("default");
        assertThat(shown.path("cacheBytes").asLong()).isEqualTo(2048);
        assertThat(shown.path("binOnPath").asBoolean()).isFalse();
        assertThat(shown.path("pathHint").asText()).isEqualTo("export PATH");
        assertThat(json.readTree(post("/api/command/machine", "{\"mavenRepository\":\"/data/m2\"}", key, null)
            .body()).path("mavenRepository").asText()).isEqualTo("/data/m2");
        assertThat(post("/api/command/machine/cache/clear", "{}", key, null).statusCode()).isEqualTo(200);
        final JsonNode installed = json.readTree(post("/api/command/machine/scripts", "{}", key, null).body());
        assertThat(installed.path("scriptsWritten").get(0).asText()).endsWith("dddlens");
        assertThat(installed.path("scriptsRemoved").get(0).asText()).endsWith("dddlens-ui");
        assertThat(post("/api/command/machine/scripts", "{}", null, null).statusCode()).isEqualTo(403);

        assertThat(machineCommands).extracting(ManageMachineUseCase.Command::action).containsExactly(
            ManageMachineUseCase.Action.SHOW, ManageMachineUseCase.Action.CHANGE,
            ManageMachineUseCase.Action.CLEAR_CACHE, ManageMachineUseCase.Action.INSTALL_SCRIPTS);
    }

    @Test
    @DisplayName("starts the analysis and answers its last result")
    void shouldAnalyse() throws Exception {
        final String key = json.readTree(get("/api/session").body()).path("key").asText();

        assertThat(json.readTree(get("/api/query/apps/shop/analysis").body()).path("run").asBoolean()).isFalse();
        final JsonNode started = json.readTree(post("/api/command/apps/shop/analysis", "", key, null).body());
        assertThat(started.path("profile").asText()).isEqualTo("hexagonal");
        assertThat(started.path("finished").asText()).isEqualTo("2026-11-20T09:00:00Z");
    }

    @Test
    @DisplayName("answers the history of the workspace and of an application, the comparison and views in a state")
    void shouldAnswerHistoryAndComparison() throws Exception {
        final JsonNode history = json.readTree(get("/api/query/apps/shop/history?skip=0&limit=5").body());
        assertThat(history.path("subject").path("id").asText()).isEqualTo("shop");
        assertThat(history.path("more").asBoolean()).isTrue();
        assertThat(history.path("entries").get(0).path("problem").asText()).isEqualTo("old format");
        assertThat(history.path("entries").get(0).path("time").asText()).isEqualTo("1970-01-01T00:00:00Z");
        assertThat(get("/api/query/history?skip=20").statusCode()).isEqualTo(200);
        assertThat(get("/api/query/history?limit=0").statusCode()).isEqualTo(400);
        assertThat(get("/api/query/history?limit=many").statusCode()).isEqualTo(400);

        final JsonNode comparison = json.readTree(get("/api/query/compare?from=abc&to=WORKING").body());
        assertThat(comparison.path("to").asText()).isEqualTo("WORKING");
        assertThat(comparison.path("differences").get(0).path("change").asText()).isEqualTo("CHANGED");
        assertThat(get("/api/query/compare?from=abc").statusCode()).isEqualTo(400);

        get("/api/query/apps/shop/parts/Sales?state=abc");
        assertThat(queries.getLast()).isEqualTo(new ViewQuery.At("abc", new ViewQuery.Part("shop", "Sales")));
    }

    @Test
    @DisplayName("serves the images and pages of the workspace and nothing outside it")
    void shouldServeTheFilesOfTheWorkspace() throws Exception {
        Files.createDirectories(workspace.resolve("out"));
        Files.writeString(workspace.resolve("out/index.html"), "<p>page</p>", StandardCharsets.UTF_8);
        Files.writeString(workspace.resolve("out/secret.txt"), "secret", StandardCharsets.UTF_8);
        Files.writeString(workspace.getParent().resolve("outside.html"), "outside", StandardCharsets.UTF_8);

        final HttpResponse<String> page = get("/api/files/out/index.html");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("content-type").orElseThrow()).startsWith("text/html");
        assertThat(page.body()).isEqualTo("<p>page</p>");

        assertThat(get("/api/files/out/secret.txt").statusCode()).isEqualTo(404);
        assertThat(get("/api/files/out/missing.html").statusCode()).isEqualTo(404);
        assertThat(get("/api/files/..%2Foutside.html").statusCode()).isEqualTo(404);
        assertThat(get("/api/files/@up/outside.html").statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("serves the files of an output folder the workspace names outside its folder, reached with @up")
    void shouldServeTheFilesOfAnOutputFolderOutsideTheWorkspace() throws Exception {
        Files.writeString(outside.resolve("index.html"), "<p>outside</p>", StandardCharsets.UTF_8);
        final String path = workspace.relativize(outside.resolve("index.html")).toString().replace('\\', '/')
            .replace("..", WorkspaceFiles.UP);

        final HttpResponse<String> page = get("/api/files/" + path);

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).isEqualTo("<p>outside</p>");
        assertThat(WorkspaceFiles.fromUrl("@up/@up/target/self/index.html")).isEqualTo("../../target/self/index.html");
    }

    @Test
    @DisplayName("forbids browsers to keep the page, which would outlive a newer jar")
    void shouldNotLetBrowsersKeepThePage() throws Exception {
        final HttpResponse<String> page = get("/");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("cache-control")).hasValue("no-store");
    }

    @Test
    @DisplayName("reads the options of a start")
    void shouldParseTheOptions() {
        final UiMain.Options defaults = UiMain.Options.parse(new String[0]);
        assertThat(defaults).isEqualTo(new UiMain.Options(null, "127.0.0.1", UiMain.DEFAULT_PORT, true, null, false));

        final UiMain.Options all = UiMain.Options.parse(new String[] {"ws.yaml", "--port", "9000", "--host",
            "0.0.0.0", "--no-browser", "--run=order,billing"});
        assertThat(all).isEqualTo(new UiMain.Options(Path.of("ws.yaml"), "0.0.0.0", 9000, false,
            Set.of("order", "billing"), false));
        assertThat(UiMain.Options.parse(new String[] {"ws.yaml", "--run-only"}).run()).isEmpty();
        assertThat(UiMain.Options.parse(new String[] {"ws.yaml", "--run-only"}).runOnly()).isTrue();

        assertThatThrownBy(() -> UiMain.Options.parse(new String[] {"--port"})).hasMessageContaining("needs a value");
        assertThatThrownBy(() -> UiMain.Options.parse(new String[] {"--port", "x"})).hasMessageContaining("not a port");
        assertThatThrownBy(() -> UiMain.Options.parse(new String[] {"--what"})).hasMessageContaining("unknown option");
        assertThatThrownBy(() -> UiMain.Options.parse(new String[] {"a.yaml", "b.yaml"})).hasMessageContaining("only one");
        assertThatThrownBy(() -> UiMain.Options.parse(new String[] {"--run"})).hasMessageContaining("needs a workspace");
    }

    private static void waitFor(final BooleanSupplier condition) throws InterruptedException {
        final long end = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(20);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private static View.Settings settings(final String fingerprint, final boolean quickRun) {
        return new View.Settings(true, quickRun, null, "/repo", "main", null, "ws.yaml", fingerprint,
            "/repo/.dddlens/repositories", false, null, "C:/Graphviz/bin/dot.exe", "/home/.dddlens/settings.yaml", null,
            "C:/idea/bin/idea64.exe", null, null, null);
    }

    private static RuleChangeResult ruleResult(final RuleCommand command, final boolean save) {
        if ("Used".equals(command.part())) {
            return new RuleChangeResult("dddlens.yaml", "f1", "PART_IN_USE", "part", null, null, null, null, false);
        }
        return new RuleChangeResult("dddlens.yaml", save ? "f2" : "f1", null, null,
            List.of(ElementRef.type("shop", "a.B")), null, null, null, save);
    }

    private static CorrectionResult result(final CorrectionCommand command) {
        if (command.roles().contains("CODE")) {
            return new CorrectionResult("dddlens.yaml", "f1", "CODE_ROLE", "role", List.of(), false);
        }
        return new CorrectionResult("dddlens.yaml", "f1", null, null, List.of(new CorrectionResult.ExcerptLine(9,
            "  - { class: Order, role: ENTITY }", "ADDED")), false);
    }

    private HttpResponse<String> get(final String path) throws IOException, InterruptedException {
        return get(path, null);
    }

    private HttpResponse<String> get(final String path, final String origin) throws IOException, InterruptedException {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path));
        if (origin != null) {
            request.header("Origin", origin);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private ApplicationFiles files(final String application) {
        return new ApplicationFiles(application, List.of(new ApplicationFiles.File("configuration",
            ApplicationFiles.Kind.CONFIGURATION, workspace.resolve("dddlens.yaml"), 12, null),
            new ApplicationFiles.File("model.json", ApplicationFiles.Kind.OUTPUT, workspace.resolve("model.json"), 2,
                Instant.parse("2026-11-20T09:00:00Z"))));
    }

    private HttpResponse<String> post(final String path, final String body, final String key, final String origin)
            throws IOException, InterruptedException {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (key != null) {
            request.header(AccessGuard.HEADER, key);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
