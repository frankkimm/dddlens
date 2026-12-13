package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.comparison.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The reading part of the interface: one route per view, each calling the use case that loads the view.
 */
final class QueryController {

    /** States of the history on one page unless the browser asks for another number. */
    private static final int DEFAULT_PAGE = 20;

    /** Most states of the history on one page. */
    private static final int MAX_PAGE = 100;

    private final UiUseCases useCases;
    private final FullRuns fullRuns;

    private final CodeComparisons comparisons;

    private final Path log;

    /**
     * Creates the controller.
     *
     * @param useCases    the use cases
     * @param fullRuns    the full runs
     * @param comparisons the comparisons of states of the code
     * @param log         the log of the server; {@code null} for none
     */
    QueryController(final UiUseCases useCases, final FullRuns fullRuns, final CodeComparisons comparisons,
            final Path log) {
        this.log = log;
        this.useCases = Objects.requireNonNull(useCases, "useCases");
        this.fullRuns = Objects.requireNonNull(fullRuns, "fullRuns");
        this.comparisons = Objects.requireNonNull(comparisons, "comparisons");
    }

    /**
     * Registers the routes.
     *
     * @param routes the routes of the server
     */
    void register(final RoutesConfig routes) {
        routes.get("/api/query/status", ctx -> view(ctx, new ViewQuery.Status()));
        routes.get("/api/query/log", ctx -> {
            final Map<String, Object> body = new LinkedHashMap<>();
            body.put("file", log == null ? null : log.toString());
            body.put("lines", ServerLog.tail(log, ServerLog.TAIL));
            body.put("limit", ServerLog.TAIL);
            ctx.json(body);
        });
        routes.get("/api/query/system", ctx -> view(ctx, new ViewQuery.System()));
        routes.get("/api/query/search", ctx -> view(ctx, new ViewQuery.Search(ctx.queryParam("q"),
            "true".equals(ctx.queryParam("all")))));
        routes.get("/api/query/apps/{app}", ctx -> view(ctx, new ViewQuery.Application(ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/channels", ctx -> view(ctx, new ViewQuery.Channels(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/processes", ctx -> view(ctx, new ViewQuery.Processes(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/processes/{id}", ctx -> view(ctx, new ViewQuery.Process(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/processes/{id}/steps/{element}", ctx -> view(ctx,
            new ViewQuery.ProcessStep(ctx.pathParam("app"), ctx.pathParam("id"), ctx.pathParam("element"))));
        routes.get("/api/query/apps/{app}/performers", ctx -> view(ctx, new ViewQuery.Performers(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/processes/{id}/model", ctx -> view(ctx, new ViewQuery.ProcessModel(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.get("/api/query/system/contract-channels", ctx -> view(ctx, new ViewQuery.ContractChannels()));
        routes.get("/api/query/system/processes", ctx -> view(ctx, new ViewQuery.ProcessMap()));
        routes.get("/api/query/apps/{app}/properties", ctx -> view(ctx, new DeploymentQuery.Properties(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/reachability", ctx -> view(ctx, new DeploymentQuery.Reachability(
            ctx.pathParam("app"))));
        routes.get("/api/query/deployment", ctx -> view(ctx, new DeploymentQuery.Overview()));
        routes.get("/api/query/deployment/icons", ctx -> view(ctx, new DeploymentQuery.Icons()));
        routes.get("/api/query/deployment/reachability", ctx -> view(ctx, new DeploymentQuery.Reachability(null)));
        routes.get("/api/query/deployment/mesh", ctx -> view(ctx, new DeploymentQuery.Mesh()));
        routes.get("/api/query/deployment/compare/{app}", ctx -> view(ctx, new DeploymentQuery.Comparison(
            ctx.pathParam("app"), ctx.queryParam("from"), ctx.queryParam("to"))));
        routes.get("/api/query/deployment/sources", ctx -> view(ctx, new DeploymentQuery.Source(
            ctx.queryParam("repository"), ctx.queryParam("ref"), ctx.queryParam("path"))));
        routes.get("/api/query/deployment/{environment}/{app}", ctx -> view(ctx, new DeploymentQuery.Tree(
            ctx.pathParam("environment"), ctx.pathParam("app"))));
        routes.get("/api/query/deployment/{environment}/{app}/resources/{namespace}/{kind}/{name}",
            ctx -> view(ctx, new DeploymentQuery.Resource(ctx.pathParam("environment"), ctx.pathParam("app"),
                ctx.pathParam("namespace"), ctx.pathParam("kind"), ctx.pathParam("name"))));
        routes.get("/api/query/system/contract-channels/{name}", ctx -> view(ctx, new ViewQuery.ContractChannel(
            ctx.pathParam("name"))));
        routes.get("/api/query/apps/{app}/types", ctx -> view(ctx, new ViewQuery.Types(ctx.pathParam("app"),
            ctx.queryParam("q"), ctx.queryParam("role"), ctx.queryParam("source"), ctx.queryParam("layer"),
            ctx.queryParam("part"), "true".equals(ctx.queryParam("noRole")))));
        routes.get("/api/query/apps/{app}/types/{id}", ctx -> view(ctx, new ViewQuery.Type(ctx.pathParam("app"),
            ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/types/{id}/source", ctx -> ctx.json(useCases.readSourceFile().execute(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/parts/{id}", ctx -> view(ctx, new ViewQuery.Part(ctx.pathParam("app"),
            ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/use-cases/{id}", ctx -> view(ctx, new ViewQuery.UseCase(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/interfaces/{id}", ctx -> view(ctx, new ViewQuery.Interface(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.get("/api/query/frontends/{frontend}", ctx -> view(ctx, new ViewQuery.Frontend(
            ctx.pathParam("frontend"))));
        // the identifiers of routes and of operations may hold slashes, which the server takes unencoded only
        routes.get("/api/query/frontends/{frontend}/routes/<id>", ctx -> view(ctx, new ViewQuery.Route(
            ctx.pathParam("frontend"), ctx.pathParam("id"))));
        routes.get("/api/query/frontends/{frontend}/elements/{id}", ctx -> view(ctx, new ViewQuery.FrontendElement(
            ctx.pathParam("frontend"), ctx.pathParam("id"))));
        routes.get("/api/query/operations/<id>", ctx -> view(ctx, new ViewQuery.Operation(ctx.pathParam("id"))));
        routes.get("/api/query/specifications/<id>", ctx -> view(ctx, new ViewQuery.Specification(
            ctx.pathParam("id"))));
        routes.get("/api/query/apps/{app}/types/{id}/fix", ctx -> ctx.json(useCases.loadFixOptions().execute(
            ctx.pathParam("app"), ctx.pathParam("id"))));
        routes.post("/api/query/apps/{app}/corrections/preview", ctx -> ctx.json(useCases.previewCorrection()
            .execute(CommandController.command(ctx.pathParam("app"), ctx.bodyAsClass(
                CommandController.CorrectionRequest.class)))));
        routes.get("/api/query/apps/{app}/use-cases/{id}/access", ctx -> {
            final String table = ctx.queryParam("table");
            if (table == null || table.isBlank()) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The table is missing");
            }
            ctx.json(useCases.loadAccessOptions().execute(ctx.pathParam("app"), ctx.pathParam("id"), table));
        });
        routes.post("/api/query/apps/{app}/access/preview", ctx -> ctx.json(useCases.previewAccess().execute(
            CommandController.accessCommand(ctx.pathParam("app"), ctx.bodyAsClass(
                CommandController.AccessRequest.class)))));
        routes.get("/api/query/apps/{app}/configuration", ctx -> ctx.json(useCases.loadConfiguration().execute(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/configuration/effective", ctx -> {
            if (useCases.loadEffectiveConfiguration() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT,
                    "The effective configuration is not offered");
            }
            ctx.json(useCases.loadEffectiveConfiguration().execute(ctx.pathParam("app")));
        });
        routes.post("/api/query/apps/{app}/rules/preview", ctx -> ctx.json(useCases.previewRuleChange().execute(
            CommandController.ruleCommand(ctx.pathParam("app"), ctx.bodyAsClass(CommandController.RuleRequest.class)))));
        routes.get("/api/query/code-comparisons/current", ctx -> {
            final CodeComparisons.Comparison comparison = comparisons.current();
            if (comparison == null) {
                ctx.status(204);
            } else {
                ctx.json(comparison);
            }
        });
        routes.get("/api/query/apps/{app}/code-states", ctx -> {
            if (useCases.loadCodeStates() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "States of the code are not offered");
            }
            ctx.json(useCases.loadCodeStates().execute(new LoadCodeStatesUseCase.CodeStatesQuery(workspaceFile(),
                ctx.pathParam("app"))));
        });
        routes.get("/api/query/apps/{app}/code-states/check", ctx -> {
            if (useCases.checkCodeState() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "States of the code are not offered");
            }
            ctx.json(useCases.checkCodeState().execute(new CheckCodeStateUseCase.CheckStateQuery(workspaceFile(),
                ctx.pathParam("app"), ctx.queryParam("state"))));
        });
        routes.get("/api/query/apps/{app}/files", ctx -> {
            if (useCases.loadApplicationFiles() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The files of an application are not offered");
            }
            final ApplicationFiles files = useCases.loadApplicationFiles().execute(workspaceFile(), ctx.pathParam("app"));
            ctx.json(Map.of("application", files.application(), "files", files.files().stream()
                .map(QueryController::fileView).toList()));
        });
        routes.get("/api/query/apps/{app}/files/{name}", ctx -> {
            if (useCases.readApplicationFile() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The files of an application are not offered");
            }
            final ApplicationFiles.Content content = useCases.readApplicationFile().execute(
                new ReadApplicationFileUseCase.ReadFileQuery(workspaceFile(), ctx.pathParam("app"),
                    ctx.pathParam("name")));
            final Map<String, Object> body = fileView(content.file());
            body.put("content", content.content());
            ctx.json(body);
        });
        routes.get("/api/query/path-dialog", ctx -> ctx.json(Map.of("available",
            useCases.checkPathDialog() != null && useCases.checkPathDialog().execute())));
        routes.get("/api/query/copies", ctx -> ctx.json(copies(useCases, true)));
        routes.get("/api/query/runs/current", ctx -> {
            final FullRuns.Run run = fullRuns.current();
            if (run == null) {
                ctx.status(204);
            } else {
                ctx.json(run);
            }
        });
        routes.get("/api/query/settings", ctx -> ctx.json(useCases.loadSettings().execute()));
        routes.get("/api/query/apps/{app}/changes", ctx -> ctx.json(useCases.loadPendingChanges().execute(
            ctx.pathParam("app"))));
        routes.get("/api/query/apps/{app}/analysis", ctx -> ctx.json(useCases.loadAnalysis().execute(
            ctx.pathParam("app"))));
        routes.post("/api/query/wizard/inspect", ctx -> ctx.json(useCases.inspectSources().execute(
            ctx.bodyAsClass(Wizard.Sources.class))));
        routes.get("/api/query/history", ctx -> ctx.json(useCases.loadHistory().execute(null, skip(ctx),
            limit(ctx))));
        routes.get("/api/query/apps/{app}/history", ctx -> ctx.json(useCases.loadHistory().execute(
            ctx.pathParam("app"), skip(ctx), limit(ctx))));
        routes.get("/api/query/compare", ctx -> ctx.json(useCases.loadComparison().execute(
            required(ctx, "from"), required(ctx, "to"))));
        routes.get("/api/query/code-changes", ctx -> ctx.json(useCases.loadCodeChanges().execute(
            ctx.queryParam("app"), required(ctx, "from"), required(ctx, "to"))));
        routes.get("/api/query/code-changes/file", ctx -> ctx.json(useCases.loadCodeDiff().execute(
            required(ctx, "app"), required(ctx, "from"), required(ctx, "to"), required(ctx, "path"))));
        routes.get("/api/query/reach/{kind}/{id}", ctx -> view(ctx, new ViewQuery.Reach(kind(ctx.pathParam("kind")),
            ctx.pathParam("id"))));
    }

    /**
     * Lists or removes the copies of states of the open workspace; copies of fixed states stay.
     *
     * @param useCases the use cases
     * @param dryRun   {@code true} to list only
     * @return the copies with what was or would be removed
     */
    private static Map<String, Object> fileView(final ApplicationFiles.File file) {
        final Map<String, Object> view = new LinkedHashMap<>();
        view.put("name", file.name());
        view.put("kind", file.kind().name().toLowerCase(Locale.ROOT));
        view.put("path", file.path().toString());
        view.put("bytes", file.bytes());
        view.put("modified", file.modified() == null ? null : file.modified().toString());
        return view;
    }

    private Path workspaceFile() {
        final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
        return Path.of(status.file()).toAbsolutePath().normalize();
    }

    static CopiesView copies(final UiUseCases useCases, final boolean dryRun) {
        return copies(useCases, dryRun, false);
    }

    /**
     * Lists the copies of states or removes them.
     *
     * @param useCases the use cases
     * @param dryRun   {@code true} to list only
     * @param all      {@code true} to remove also the copies of fixed states
     * @return the copies and how many were or would be removed
     */
    static CopiesView copies(final UiUseCases useCases, final boolean dryRun, final boolean all) {
        if (useCases.clearCopies() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Copies are not offered");
        }
        final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
        final ClearedCopies cleared = useCases.clearCopies().execute(
            new ClearCopiesUseCase.ClearCopiesCommand(Path.of(status.file()), null, dryRun, all));
        return new CopiesView(cleared.copies().stream().map(copy -> new CopyView(copy.project(), copy.commit(),
            copy.bytes(), copy.lastUsed().toString(), cleared.kept().contains(copy))).toList(),
            cleared.removed().size());
    }

    /**
     * The copies of states.
     *
     * @param copies  the copies
     * @param removed number of copies removed, or with a listing that would be removed
     */
    record CopiesView(List<CopyView> copies, int removed) {
    }

    /**
     * One copy.
     *
     * @param project  name of the project folder
     * @param commit   full commit or {@code null}
     * @param bytes    size on disk
     * @param lastUsed when it was used last
     * @param fixed    {@code true} if a fixed state of the workspace file points to it
     */
    record CopyView(String project, String commit, long bytes, String lastUsed, boolean fixed) {
    }

    private void view(final Context ctx, final ViewQuery query) {
        final String state = ctx.queryParam("state");
        ctx.json(useCases.loadView().execute(state == null || state.isBlank() ? query
            : new ViewQuery.At(state, query)));
    }

    private static int skip(final Context ctx) {
        return number(ctx, "skip", 0, 0, Integer.MAX_VALUE);
    }

    private static int limit(final Context ctx) {
        return number(ctx, "limit", DEFAULT_PAGE, 1, MAX_PAGE);
    }

    private static int number(final Context ctx, final String name, final int fallback, final int min,
            final int max) {
        final String value = ctx.queryParam(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            final int number = Integer.parseInt(value);
            if (number < min || number > max) {
                throw new DddlensException(DddlensException.INVALID_INPUT, name + " must be between " + min
                    + " and " + max);
            }
            return number;
        } catch (final NumberFormatException wrong) {
            throw new DddlensException(DddlensException.INVALID_INPUT, name + " must be a number", wrong);
        }
    }

    private static String required(final Context ctx, final String name) {
        final String value = ctx.queryParam(name);
        if (value == null || value.isBlank()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, name + " is required");
        }
        return value;
    }

    private static ElementRef.Kind kind(final String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "table" -> ElementRef.Kind.TABLE;
            case "external" -> ElementRef.Kind.EXTERNAL;
            case "channel" -> ElementRef.Kind.CHANNEL;
            default -> throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown kind of target: " + name);
        };
    }
}
