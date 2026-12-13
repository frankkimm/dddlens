package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.recording.model.ChannelAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.ExternalChannelCommand;
import de.kimmlingen.dddlens.application.recording.model.PrefixCommand;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The writing part of the interface: each route starts one use case. All routes are guarded by the
 * {@link AccessGuard}.
 */
final class CommandController {

    private static final Logger LOG = LoggerFactory.getLogger(CommandController.class);

    private final UiUseCases useCases;
    private final RunRegistry runs;
    private final FullRuns fullRuns;

    private final CodeComparisons comparisons;

    /**
     * Creates the controller.
     *
     * @param useCases the use cases
     * @param runs     the quick runs after corrections
     * @param fullRuns    the full runs
     * @param comparisons the comparisons of states of the code
     */
    CommandController(final UiUseCases useCases, final RunRegistry runs, final FullRuns fullRuns,
            final CodeComparisons comparisons) {
        this.useCases = Objects.requireNonNull(useCases, "useCases");
        this.runs = Objects.requireNonNull(runs, "runs");
        this.fullRuns = Objects.requireNonNull(fullRuns, "fullRuns");
        this.comparisons = Objects.requireNonNull(comparisons, "comparisons");
    }

    /**
     * Registers the routes.
     *
     * @param routes the routes of the server
     */
    void register(final RoutesConfig routes) {
        routes.post("/api/command/workspace/open", ctx -> {
            final OpenRequest request = ctx.bodyAsClass(OpenRequest.class);
            if (request == null || request.path() == null || request.path().isBlank()) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The path of the workspace file is missing");
            }
            final Path workspace = Path.of(request.path().trim());
            ctx.json(useCases.openWorkspace().execute(workspace));
            LOG.info("workspace opened: {}", workspace.toAbsolutePath().normalize());
            runs.prepare();
        });
        routes.post("/api/command/wizard/build-test", ctx -> {
            final BuildTestRequest request = ctx.bodyAsClass(BuildTestRequest.class);
            ctx.json(useCases.testBuildCommand().execute(request.directory(), request.command()));
        });
        routes.post("/api/command/wizard/save", ctx -> {
            final Wizard.Saved saved = useCases.saveWorkspace().execute(ctx.bodyAsClass(Wizard.Save.class));
            ctx.json(saved);
            if (saved.workspaceFile() != null) {
                runs.prepare();
            }
        });
        routes.post("/api/command/wizard/apps/{app}/configuration", ctx -> {
            final ProfileRequest request = ctx.bodyAsClass(ProfileRequest.class);
            ctx.json(useCases.generateConfiguration().execute(ctx.pathParam("app"),
                request == null || request.profile() == null || request.profile().isBlank() ? null
                    : request.profile()));
        });
        routes.post("/api/command/apps/{app}/corrections", this::correct);
        routes.post("/api/command/apps/{app}/rules", this::changeRules);
        routes.post("/api/command/apps/{app}/access", this::setAccess);
        routes.post("/api/command/frontends/{frontend}/prefixes", ctx -> {
            if (useCases.setPrefix() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Setting prefixes is not offered");
            }
            final PrefixRequest request = ctx.bodyAsClass(PrefixRequest.class);
            ctx.json(useCases.setPrefix().execute(new PrefixCommand(ctx.pathParam("frontend"), request.prefix(),
                request.application(), request.rewrite())));
        });
        routes.post("/api/command/workspace/channel-assignments", ctx -> {
            if (useCases.assignChannel() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Assigning channels is not offered");
            }
            final ChannelAssignmentRequest request = ctx.bodyAsClass(ChannelAssignmentRequest.class);
            ctx.json(useCases.assignChannel().execute(new ChannelAssignmentCommand(request.application(),
                request.key(), request.contract())));
        });
        routes.post("/api/command/workspace/processes", ctx -> {
            if (useCases.addProcessSource() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Adding process sources is not offered");
            }
            final ProcessSourceRequest request = ctx.bodyAsClass(ProcessSourceRequest.class);
            final ProcessSourceCommand command;
            try {
                command = new ProcessSourceCommand(request.application(), request.path(), request.repository(),
                    request.commit(), request.directory(), request.artifact());
            } catch (final IllegalArgumentException | NullPointerException e) {
                throw new DddlensException(DddlensException.INVALID_INPUT, e.getMessage(), e);
            }
            ctx.json(useCases.addProcessSource().execute(command));
        });
        routes.post("/api/command/workspace/process-messages", ctx -> {
            if (useCases.assignProcessMessage() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Assigning messages is not offered");
            }
            final ProcessMessageRequest request = ctx.bodyAsClass(ProcessMessageRequest.class);
            final ProcessMessageCommand command;
            try {
                command = new ProcessMessageCommand(request.application(), request.message(), request.channel(),
                    request.contract());
            } catch (final IllegalArgumentException e) {
                throw new DddlensException(DddlensException.INVALID_INPUT, e.getMessage(), e);
            }
            ctx.json(useCases.assignProcessMessage().execute(command));
        });
        routes.post("/api/command/workspace/deployment-assignments", ctx -> {
            if (useCases.assignDeployment() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Assigning deliveries is not offered");
            }
            final DeploymentAssignmentRequest request = ctx.bodyAsClass(DeploymentAssignmentRequest.class);
            final DeploymentAssignmentCommand command;
            try {
                command = new DeploymentAssignmentCommand(request == null ? null : request.application(),
                    request == null ? null : request.images(), request == null ? null : request.charts());
            } catch (final IllegalArgumentException e) {
                throw new DddlensException(DddlensException.INVALID_INPUT, e.getMessage());
            }
            ctx.json(useCases.assignDeployment().execute(command));
        });
        routes.post("/api/command/workspace/external-systems/{name}/receives", ctx -> externalChannel(ctx, false));
        routes.post("/api/command/workspace/external-systems/{name}/sends", ctx -> externalChannel(ctx, true));
        routes.post("/api/command/runs", ctx -> {
            final RunRequest request = ctx.bodyAsClass(RunRequest.class);
            ctx.status(202).json(fullRuns.start(request == null ? List.of() : request.applications(),
                request != null && request.record(), request == null ? null : request.message(),
                request == null || request.build() == null || request.build(),
                request == null ? null : request.source(), request != null && Boolean.TRUE.equals(request.current()),
                request == null || request.images() == null || request.images()));
        });
        routes.post("/api/command/code-comparisons", ctx -> {
            final CompareRequest request = ctx.bodyAsClass(CompareRequest.class);
            if (request == null || request.application() == null || request.from() == null
                || request.from().isBlank()) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "A comparison needs application and from");
            }
            ctx.status(202).json(comparisons.start(request.application(), request.from(), request.to(),
                request.build() == null || request.build(), request.source()));
        });
        routes.post("/api/command/path-dialog", ctx -> {
            final PathDialogRequest request = ctx.bodyAsClass(PathDialogRequest.class);
            final PathKind kind = request == null ? null : switch (String.valueOf(request.kind())) {
                case "directory" -> PathKind.DIRECTORY;
                case "yaml" -> PathKind.YAML_FILE;
                case "program" -> PathKind.PROGRAM;
                default -> null;
            };
            if (kind == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The kind is directory, yaml or program");
            }
            if (useCases.choosePath() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "The dialog of the system is not offered");
            }
            final Path start = request.start() == null || request.start().isBlank() ? null
                : Path.of(request.start().strip());
            final String chosen = useCases.choosePath().execute(new ChoosePathUseCase.ChoosePathQuery(kind,
                request.title(), start)).map(Path::toString).orElse(null);
            final Map<String, Object> body = new LinkedHashMap<>();
            body.put("path", chosen);
            ctx.json(body);
        });
        routes.post("/api/command/copies/clear", ctx -> {
            final String body = ctx.body();
            final ClearRequest request = body == null || body.isBlank() ? null : ctx.bodyAsClass(ClearRequest.class);
            ctx.json(QueryController.copies(useCases, false, request != null && Boolean.TRUE.equals(request.all())));
        });
        routes.post("/api/command/runs/{id}/cancel", ctx -> {
            if (!fullRuns.cancel(ctx.pathParam("id"))) {
                throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "No running run " + ctx.pathParam("id"));
            }
            ctx.status(202).json(Map.of("id", ctx.pathParam("id")));
        });
        routes.post("/api/command/record", ctx -> {
            final RunRequest request = ctx.bodyAsClass(RunRequest.class);
            ctx.json(useCases.recordState().execute(request == null || request.applications() == null ? Set.of()
                : Set.copyOf(request.applications()), true, request == null ? null : request.message()));
        });
        routes.post("/api/command/settings", ctx -> {
            final SettingsRequest request = ctx.bodyAsClass(SettingsRequest.class);
            ctx.json(useCases.changeSettings().execute(new SettingsCommand(request.recording(), request.quickRun(),
                request.commitMessage(), request.fingerprint(), request.checkouts(), request.graphvizDot(),
                request.intellij(), request.vscode(), request.buildDependencies())));
        });
        routes.post("/api/command/apps/{app}/types/{id}/open", ctx -> {
            final IdeRequest ideRequest = ctx.bodyAsClass(IdeRequest.class);
            open(ctx, ideRequest == null ? null : ideRequest.ide(), ide -> new OpenInIdeUseCase.Command(
                ctx.pathParam("app"), ctx.pathParam("id"), ide));
        });
        routes.post("/api/command/deployment/sources/open", ctx -> {
            final SourceOpenRequest request = ctx.bodyAsClass(SourceOpenRequest.class);
            if (request == null || blank(request.repository()) || blank(request.path())) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "A file needs a repository and a path");
            }
            open(ctx, request.ide(), ide -> OpenInIdeUseCase.Command.file(new SourceLocation(request.repository(),
                request.ref(), null, request.path(), request.line()), ide));
        });
        routes.post("/api/command/deployment/charts/dependencies", ctx -> {
            if (useCases.fetchChartDependencies() == null) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Fetching dependencies is not offered");
            }
            final ChartDependenciesRequest request = ctx.bodyAsClass(ChartDependenciesRequest.class);
            if (request == null || blank(request.repository()) || blank(request.path())) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "A chart needs a repository and a path");
            }
            final DependencyBuild built = useCases.fetchChartDependencies().execute(request.repository(),
                request.ref(), request.path());
            ctx.json(Map.of("outcome", built.outcome().name(), "message", built.message()));
        });
        routes.post("/api/command/apps/{app}/changes/discard", ctx -> {
            final SettingsRequest request = ctx.bodyAsClass(SettingsRequest.class);
            ctx.json(useCases.discardChanges().execute(ctx.pathParam("app"), request.fingerprint()));
            quick(ctx.pathParam("app"));
        });
        routes.post("/api/command/apps/{app}/changes/commit", ctx -> {
            final CommitRequest request = ctx.bodyAsClass(CommitRequest.class);
            ctx.json(useCases.commitChanges().execute(ctx.pathParam("app"), request.fingerprint(),
                request.message()));
        });
        routes.post("/api/command/apps/{app}/quick-run", ctx -> {
            runs.quick(ctx.pathParam("app"));
            ctx.status(202).json(Map.of("application", ctx.pathParam("app")));
        });
        routes.post("/api/command/apps/{app}/analysis", ctx -> ctx.json(useCases.startAnalysis().execute(
            ctx.pathParam("app"))));
    }

    /**
     * Declares that an external system sends to or receives from a contract channel.
     */
    /** Opens a type or a file in the development environment named in the request and answers what was opened. */
    private void open(final Context ctx, final String name, final Function<Ide, OpenInIdeUseCase.Command> command) {
        final Ide ide = switch (String.valueOf(name)) {
            case "idea" -> Ide.INTELLIJ;
            case "vscode" -> Ide.VSCODE;
            default -> null;
        };
        if (ide == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT,
                "The development environment is idea or vscode");
        }
        if (useCases.openInIde() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT,
                "Opening in a development environment is not offered");
        }
        final OpenInIdeUseCase.Result result = useCases.openInIde().execute(command.apply(ide));
        if (result.opened()) {
            LOG.info("opened {}:{} with {}", result.file(), result.line(), result.program());
        } else {
            LOG.warn("no program for {} found to open {}", ide.label(), result.file());
        }
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("opened", result.opened());
        body.put("ide", ide.label());
        body.put("program", result.program());
        body.put("file", result.file());
        body.put("line", result.line());
        ctx.json(body);
    }

    private void externalChannel(final Context ctx, final boolean sends) {
        if (useCases.declareExternalChannel() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Declaring channels is not offered");
        }
        final ExternalChannelRequest request = ctx.bodyAsClass(ExternalChannelRequest.class);
        ctx.json(useCases.declareExternalChannel().execute(new ExternalChannelCommand(ctx.pathParam("name"), sends,
            request.contract(), request.subscription())));
    }

    /**
     * Saves a correction and starts the quick run of the application; a rejection is answered with 400 and its
     * reason.
     */
    private void correct(final Context ctx) {
        final String application = ctx.pathParam("app");
        final CorrectionResult result = useCases.correctAssignment().execute(command(application,
            ctx.bodyAsClass(CorrectionRequest.class)));
        if (!result.saved()) {
            rejected(ctx, result.rejection(), result.field());
            return;
        }
        quick(application);
        ctx.json(result);
    }

    /**
     * Saves a change of rules or parts and starts the quick run of the application; a rejection is answered with
     * 400 and its reason.
     */
    private void changeRules(final Context ctx) {
        final String application = ctx.pathParam("app");
        final RuleChangeResult result = useCases.changeRules().execute(ruleCommand(application,
            ctx.bodyAsClass(RuleRequest.class)));
        if (!result.saved()) {
            rejected(ctx, result.rejection(), result.field());
            return;
        }
        quick(application);
        ctx.json(result);
    }

    /**
     * Starts the quick run of an application unless the settings of the workspace switch it off.
     */
    private void quick(final String application) {
        boolean wanted = true;
        try {
            wanted = useCases.loadSettings().execute().quickRun();
        } catch (final RuntimeException e) {
            // without readable settings the default holds
        }
        if (wanted) {
            runs.quick(application);
        }
    }

    private static void rejected(final Context ctx, final String code, final String field) {
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("status", 400);
        body.put("detail", "The change is not allowed: " + code);
        body.put("field", field);
        ctx.status(400).json(body).contentType("application/problem+json");
    }

    /**
     * Turns a request of the browser to change rules or parts into the command of the use cases.
     *
     * @param application name of the application
     * @param request     the request
     * @return the command
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} for a missing or unknown kind
     */
    static RuleCommand ruleCommand(final String application, final RuleRequest request) {
        if (request == null || request.kind() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The kind of the change is missing");
        }
        final RuleCommand.Kind kind;
        try {
            kind = RuleCommand.Kind.valueOf(request.kind().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown kind of change " + request.kind(), e);
        }
        return new RuleCommand(application, kind, request.index(), request.rule(), request.part(), request.newPart(),
            request.fingerprint(), request.adopted());
    }

    /**
     * Turns a request of the browser into the command of the use cases.
     *
     * @param application name of the application
     * @param request     the request
     * @return the command
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} for a missing type or unknown kind
     */
    static CorrectionCommand command(final String application, final CorrectionRequest request) {
        if (request == null || request.type() == null || request.type().isBlank() || request.kind() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The kind and type of the correction are missing");
        }
        final CorrectionCommand.Kind kind;
        try {
            kind = CorrectionCommand.Kind.valueOf(request.kind().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown kind of correction " + request.kind(),
                e);
        }
        return new CorrectionCommand(application, kind, request.type(), request.roles(), request.details(),
            request.part(), request.fingerprint(), request.adopted());
    }

    /**
     * Request to open a workspace.
     *
     * @param path path of the workspace file on this computer
     */
    record OpenRequest(String path) {
    }

    /**
     * Body of setting a prefix of a frontend.
     *
     * @param prefix      the prefix
     * @param application the application that serves it; {@code null} or empty removes the prefix
     * @param rewrite     what the prefix becomes; {@code null} if it is kept
     */
    record PrefixRequest(String prefix, String application, String rewrite) {
    }

    /**
     * Body of assigning a channel of the code to a contract channel.
     *
     * @param application the application
     * @param key         configuration key or constant name of the channel
     * @param contract    the contract channel, {@code channel} or {@code specification#channel}
     */
    record ChannelAssignmentRequest(String application, String key, String contract) {
    }

    /**
     * Body of adding a further source of process models to an application.
     *
     * @param application the application
     * @param path        a folder or file relative to the workspace file
     * @param repository  URL of a Git repository
     * @param commit      commit or tag in the repository
     * @param directory   folder in the repository
     * @param artifact    Maven coordinate of an artifact
     */
    record ProcessSourceRequest(String application, String path, String repository, String commit,
            String directory, String artifact) {
    }

    /**
     * Body of assigning a message of a process to a channel.
     *
     * @param application the application
     * @param message     the name of the message
     * @param channel     a channel of the application, or {@code null}
     * @param contract    a contract channel, or {@code null}
     */
    record ProcessMessageRequest(String application, String message, String channel, String contract) {
    }

    /**
     * Body of naming images and charts of an application for its deliveries.
     *
     * @param application the application
     * @param images      names of images to add
     * @param charts      paths or names of charts to add
     */
    record DeploymentAssignmentRequest(String application, List<String> images, List<String> charts) {
    }

    /**
     * Body of declaring a channel of an external system.
     *
     * @param contract     the contract channel
     * @param subscription the queue or subscription the system reads through; {@code null} if none
     */
    record ExternalChannelRequest(String contract, String subscription) {
    }

    /**
     * Request to open the source of a type in a development environment.
     *
     * @param ide {@code idea} or {@code vscode}
     */
    record IdeRequest(String ide) {
    }

    /**
     * Request to open a file of a copy of the deliveries in a development environment.
     *
     * @param ide        {@code idea} or {@code vscode}
     * @param repository address of the repository as named in the deliveries
     * @param ref        branch, tag or commit as named
     * @param path       the file in the repository
     * @param line       the line, from 1; 0 for the file
     */
    record SourceOpenRequest(String ide, String repository, String ref, String path, int line) {
    }

    /**
     * A full run or recording as the browser asks for it.
     *
     * @param applications the applications; empty for all
     * @param record       {@code true} to record the outputs as a commit afterwards
     * @param message      text of the user for the commit; {@code null} for none
     * @param build        {@code false} to take the classes as they are, without build; {@code null} builds
     * @param source       {@code sources} to compile the sources without build, {@code classes} to read only the
     *                     compiled classes; {@code null} for the source the workspace file sets for each application
     * @param current      {@code true} to analyse what the project directories have checked out, also where the
     *                     workspace file fixes a state
     * @param images       {@code false} to render no images and keep those of earlier runs; {@code null} renders
     */
    record RunRequest(List<String> applications, boolean record, String message, Boolean build, String source,
            Boolean current, Boolean images) {
    }

    /**
     * Which copies to remove, as the browser asks for it.
     *
     * @param all {@code true} also for the copies of fixed states; {@code null} or {@code false} for the others only
     */
    record ClearRequest(Boolean all) {
    }

    /**
     * A dialog of the system to choose a path, as the browser asks for it.
     *
     * @param kind  {@code directory}, {@code yaml} or {@code program}
     * @param title title of the dialog
     * @param start folder or file the dialog starts at; {@code null} for the default
     */
    record PathDialogRequest(String kind, String title, String start) {
    }

    /**
     * A comparison of two states of the code, as the browser asks for it.
     *
     * @param application name of the application
     * @param from        older state: branch, tag or commit
     * @param to          newer state; {@code null} for what the project directory has checked out
     * @param build       {@code false} to take the classes as they are; {@code null} builds
     * @param source      {@code sources} to compile the sources without build; {@code null} or {@code classes}
     */
    record CompareRequest(String application, String from, String to, Boolean build, String source) {
    }

    /**
     * A commit of the changes of a configuration, as the browser asks for it.
     *
     * @param fingerprint fingerprint of the file the user saw
     * @param message     text of the user for the commit; {@code null} for the default
     */
    record CommitRequest(String fingerprint, String message) {
    }

    /**
     * A chart of the deliveries whose dependencies are to be fetched.
     *
     * @param repository address of the repository as named in the deliveries
     * @param ref        branch, tag or commit as named
     * @param path       the folder of the chart in the repository
     */
    record ChartDependenciesRequest(String repository, String ref, String path) {
    }

    /**
     * Settings of the web UI or the fingerprint of a file, as the browser sends them.
     *
     * @param recording     record full runs as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message
     * @param fingerprint   fingerprint of the file the user saw
     * @param checkouts     folder for copies; empty for the default; {@code null} leaves it as it is
     * @param graphvizDot   path of the Graphviz program for this computer; empty to look for it; {@code null} leaves it
     * @param intellij      path of the program of IntelliJ IDEA; empty to look for it; {@code null} leaves it
     * @param vscode        path of the program of VS Code; empty to look for it; {@code null} leaves it
     * @param buildDependencies whether runs fetch missing dependencies of charts; {@code null} leaves it as it is
     */
    record SettingsRequest(boolean recording, boolean quickRun, String commitMessage, String fingerprint,
            String checkouts, String graphvizDot, String intellij, String vscode, Boolean buildDependencies) {
    }

    /**
     * A build command to try in the wizard.
     *
     * @param directory the project folder
     * @param command   the command
     */
    record BuildTestRequest(String directory, String command) {
    }

    /**
     * The profile for the analysis of the wizard.
     *
     * @param profile name of the profile; empty lets the analysis choose
     */
    record ProfileRequest(String profile) {
    }

    /**
     * A change of rules or parts as the browser sends it.
     *
     * @param kind        {@code ADD_RULE}, {@code CHANGE_RULE}, {@code REMOVE_RULE}, {@code ADD_PART},
     *                    {@code CHANGE_PART} or {@code REMOVE_PART}
     * @param index       position of the rule to change or remove
     * @param rule        the new rule
     * @param part        name of the part to change or remove
     * @param newPart     the part afterwards
     * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
     * @param adopted     {@code true} if a new rule adopts a proposal of the analysis
     */
    record RuleRequest(String kind, int index, RuleCommand.Rule rule, String part, RuleCommand.Part newPart,
            String fingerprint, boolean adopted) {
    }

    /**
     * A correction as the browser sends it.
     *
     * @param kind        {@code ASSIGN_ROLE}, {@code EXCLUDE}, {@code ASSIGN_PART} or {@code REMOVE_ENTRY}
     * @param type        qualified name of the type
     * @param roles       roles to assign
     * @param details     details of the role
     * @param part        part to assign
     * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
     * @param adopted     {@code true} if it adopts a proposal of the analysis
     */
    record CorrectionRequest(String kind, String type, List<String> roles, Map<String, String> details, String part,
            String fingerprint, boolean adopted) {
    }

    /**
     * Turns a request of the browser to set an access into the command of the use cases.
     *
     * @param application name of the application
     * @param request     the request
     * @return the command
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} for a missing use case, method or table
     */
    static AccessCommand accessCommand(final String application, final AccessRequest request) {
        if (request == null || blank(request.useCase()) || blank(request.method()) || blank(request.table())) {
            throw new DddlensException(DddlensException.INVALID_INPUT,
                "The use case, method and table of the access are missing");
        }
        return new AccessCommand(application, request.useCase(), request.method(), request.table(),
            blank(request.access()) ? null : request.access().toLowerCase(Locale.ROOT), request.fingerprint());
    }

    private static boolean blank(final String text) {
        return text == null || text.isBlank();
    }

    /**
     * Saves the access of a port method to a table and starts the quick run of the application; a rejection is
     * answered with 400 and its reason.
     */
    private void setAccess(final Context ctx) {
        final String application = ctx.pathParam("app");
        final CorrectionResult result = useCases.setAccess().execute(accessCommand(application,
            ctx.bodyAsClass(AccessRequest.class)));
        if (!result.saved()) {
            rejected(ctx, result.rejection(), result.field());
            return;
        }
        quick(application);
        ctx.json(result);
    }

    /**
     * The access of a port method to a table as the browser sends it.
     *
     * @param useCase     qualified name of the entry of the use case
     * @param method      the port method, {@code Type.method}
     * @param table       name of the table
     * @param access      {@code read}, {@code write} or {@code none}; {@code null} to remove the setting
     * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
     */
    record AccessRequest(String useCase, String method, String table, String access, String fingerprint) {
    }
}
