package de.kimmlingen.dddlens.adapter.in.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import io.javalin.http.ConflictResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Full runs from the web UI: one at a time, with build, progress per application and step as events, cancelling by
 * interrupting the run, and recording the outputs as a commit afterwards if asked to. The state of the last run is
 * kept so that a reloaded page can show it.
 */
final class FullRuns implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(FullRuns.class);

    /** Event when an application reaches a step. */
    static final String STAGE = "run.stage";

    /** Event when the applications are done and the outputs are being recorded as a commit. */
    static final String RECORDING = "run.recording";

    /** Event when the run ends. */
    static final String FINISHED = "run.finished";

    /** Least time between two events of the progress of one application, in milliseconds. */
    static final long PROGRESS_MILLIS = 200;

    /** File name of the build log in the output folder of an application. */
    private static final String BUILD_LOG = "build.log";

    /** A run without build that reads the compiled classes only. */
    static final String CLASSES = "classes";

    /** A run without build that compiles the sources. */
    static final String SOURCES = "sources";

    private final UiUseCases useCases;
    private final BiConsumer<String, String> events;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ObjectMapper json;
    private Run current;
    private Future<?> task;

    /**
     * Creates the registry.
     *
     * @param useCases the use cases
     * @param events   receiver of events by name and JSON data
     */
    FullRuns(final UiUseCases useCases, final BiConsumer<String, String> events) {
        this.useCases = Objects.requireNonNull(useCases, "useCases");
        this.events = Objects.requireNonNull(events, "events");
        final SimpleModule times = new SimpleModule();
        times.addSerializer(Instant.class, ToStringSerializer.instance);
        this.json = new ObjectMapper().registerModule(times).disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    }

    /**
     * Starts a full run.
     *
     * @param applications the applications; empty for all
     * @param record       {@code true} to record the outputs as a commit afterwards
     * @param message      text of the user for the commit; {@code null} for none
     * @param build        {@code false} to take the classes as they are, without build
     * @param source       {@code sources} to compile the sources without build, whatever {@code build} says;
     *                     {@code classes} to read only the compiled classes without build; {@code null} to follow
     *                     the source the workspace file sets for each application
     * @param checkedOut   {@code true} to pass over fixed states of the workspace file
     * @param images       {@code false} to render no images and keep those of earlier runs
     * @return the state of the started run
     * @throws ConflictResponse if a run is going on
     */
    synchronized Run start(final List<String> applications, final boolean record, final String message,
            final boolean build, final String source, final boolean checkedOut, final boolean images) {
        if (current != null && current.isRunning()) {
            throw new ConflictResponse("A full run is going on; wait for it or cancel it.");
        }
        final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
        final Set<String> selected = applications == null ? Set.of() : new LinkedHashSet<>(applications);
        final List<String> names = status.applications().stream().map(card -> card.ref().id())
            .filter(name -> selected.isEmpty() || selected.contains(name)).toList();
        final Path workspace = Path.of(status.file()).toAbsolutePath().normalize();
        final boolean sources = SOURCES.equals(source);
        current = new Run(UUID.randomUUID().toString(), names, record, build && !sources,
            sources ? SOURCES : build || !CLASSES.equals(source) ? null : CLASSES, checkedOut, images, Instant.now());
        final Run run = current;
        LOG.info("full run {} started: applications {}, {}, images {}, current {}, record {}", run.id,
            names, run.build ? "with build" : "without build from "
                + (run.source == null ? "the source of the workspace file" : run.source),
            images, checkedOut, record);
        task = executor.submit(() -> execute(run, workspace, selected, message));
        return run;
    }

    /**
     * Cancels the running run; nothing is recorded.
     *
     * @param id identifier of the run
     * @return {@code true} if a running run was cancelled
     */
    synchronized boolean cancel(final String id) {
        if (current == null || !current.getId().equals(id) || !current.isRunning()) {
            return false;
        }
        current.cancelled = true;
        task.cancel(true);
        return true;
    }

    /**
     * Returns the state of the last run.
     *
     * @return the state; {@code null} if none ran since the start
     */
    synchronized Run current() {
        return current;
    }

    /**
     * The options of a run: with build as the workspace file says, or without build from the classes or the
     * sources for all applications, or from what the workspace file sets for each application.
     */
    private static RunOptions options(final Run run) {
        if (run.build) {
            return RunOptions.DEFAULT.withCurrent(run.current).withImages(run.images);
        }
        final SourceSelection selection = run.source == null ? null
            : SOURCES.equals(run.source) ? SourceSelection.SOURCES : SourceSelection.CLASSES;
        return new RunOptions(true, false, null, null, selection, null, true, run.current, run.images);
    }

    private void execute(final Run run, final Path workspace, final Set<String> selected, final String message) {
        try {
            final WorkspaceResult result = useCases.runWorkspace().execute(new RunWorkspaceCommand(workspace,
                selected.isEmpty() ? null : selected, options(run), progress(run, workspace.getParent())));
            boolean successful = true;
            for (final ApplicationResult application : result.applications()) {
                run.application(application.name()).finished(application, workspace.getParent());
                successful &= !application.failed();
            }
            // an overview that could not be made leaves the one of an earlier run: the run failed
            run.system = SystemStep.of(result.system());
            if (run.system != null && !run.system.successful()) {
                LOG.warn("full run {}: system overview failed - {}", run.id, run.system.message());
                successful = false;
            }
            if (run.cancelled || Thread.currentThread().isInterrupted()) {
                run.end("cancelled", null);
            } else if (run.record) {
                // the commit may take a while, e.g. with hooks of the repository; the browser shows it
                run.recording = true;
                publish(RECORDING, run);
                run.end(successful ? "success" : "failed", useCases.recordState().execute(selected, successful,
                    message));
            } else {
                run.end(successful ? "success" : "failed", null);
            }
        } catch (final RuntimeException e) {
            run.end(run.cancelled ? "cancelled" : "failed", null);
            run.problem = String.valueOf(e.getMessage());
            LOG.error("full run {} failed", run.id, e);
        }
        LOG.info("full run {} ended: {} after {} s", run.id, run.result,
            Duration.between(run.started, run.finished).toSeconds());
        publish(FINISHED, run);
    }

    private WorkspaceProgress progress(final Run run, final Path base) {
        return new WorkspaceProgress() {
            @Override
            public void applicationStarted(final String application) {
                run.application(application).start();
                publish(STAGE, run.application(application));
            }

            @Override
            public void stepStarted(final String application, final Step step) {
                run.application(application).begin(step);
                if (step == Step.BUILD) {
                    run.application(application).built = true;
                }
                publish(STAGE, run.application(application));
            }

            @Override
            public void stepProgress(final String application, final Step step, final int done, final int total,
                    final String item) {
                if (run.application(application).worked(done, total, item)) {
                    publish(STAGE, run.application(application));
                }
            }

            @Override
            public void buildOutputLine(final String application, final String line) {
                run.application(application).line = line;
            }

            @Override
            public void buildActivity(final String application, final String line) {
                run.application(application).line = line;
                publish(STAGE, run.application(application));
            }

            @Override
            public void applicationFinished(final ApplicationResult result) {
                if (result.failed()) {
                    LOG.warn("{} failed at {}: {}", result.name(), result.failure().stage(),
                        result.failure().message());
                } else {
                    LOG.info("{} done: {} error(s), {} warning(s), {} file(s)", result.name(), result.errorCount(),
                        result.warningCount(), result.fileCount());
                }
                run.application(result.name()).finished(result, base);
                publish(STAGE, run.application(result.name()));
            }

            @Override
            public void contextStarted(final String application) {
                final FullRuns.Step step = run.application(application);
                step.context = true;
                step.step = "CONTEXT";
                publish(STAGE, step);
            }

            @Override
            public void contextFinished(final String application, final boolean read) {
                final FullRuns.Step step = run.application(application);
                step.step = "DONE";
                step.result = read ? "success" : "failed";
                publish(STAGE, step);
            }
        };
    }

    private void publish(final String name, final Object data) {
        try {
            events.accept(name, json.writeValueAsString(data));
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("event cannot be written", e);
        }
    }

    /**
     * Stops taking new runs and interrupts a running one.
     */
    @Override
    public void close() {
        executor.shutdownNow();
    }

    /**
     * State of a full run, written by its thread and read by requests.
     */
    static final class Run {

        private final String id;
        private final Map<String, Step> applications = new LinkedHashMap<>();
        private final boolean record;
        private final boolean build;
        private final String source;
        private final boolean current;
        private final boolean images;
        private final Instant started;
        private volatile boolean cancelled;
        private volatile String result;
        private volatile Instant finished;
        private volatile RecordResult recorded;
        private volatile String problem;
        private volatile boolean recording;
        private volatile SystemStep system;

        Run(final String id, final List<String> names, final boolean record, final boolean build,
                final String source, final boolean current, final boolean images, final Instant started) {
            this.id = id;
            this.images = images;
            this.record = record;
            this.build = build;
            this.source = source;
            this.current = current;
            this.started = started;
            names.forEach(name -> applications.put(name, new Step(id, name)));
        }

        /**
         * Returns the identifier.
         *
         * @return the identifier
         */
        public String getId() {
            return id;
        }

        /**
         * Tells whether the run is going on.
         *
         * @return {@code true} until it ended
         */
        public boolean isRunning() {
            return result == null;
        }

        /**
         * Returns the result.
         *
         * @return {@code success}, {@code failed} or {@code cancelled}; {@code null} while running
         */
        public String getResult() {
            return result;
        }

        /**
         * Returns whether the run records its outputs.
         *
         * @return {@code true} if a commit follows
         */
        public boolean isRecord() {
            return record;
        }

        /**
         * Returns whether the run builds the applications.
         *
         * @return {@code false} if it takes the classes as they are
         */
        public boolean isBuild() {
            return build;
        }

        /**
         * Returns what a run without build analyses.
         *
         * @return {@code classes} or {@code sources}; {@code null} with build or where the run follows the source
         *         the workspace file sets
         */
        public String getSource() {
            return source;
        }

        /**
         * Tells whether the run passes over fixed states.
         *
         * @return {@code true} if it analyses what the project directories have checked out
         */
        public boolean isCurrent() {
            return current;
        }

        /**
         * Tells whether the run renders the images.
         *
         * @return {@code false} if it keeps the images of earlier runs
         */
        public boolean isImages() {
            return images;
        }

        /**
         * Returns when the run started.
         *
         * @return the time
         */
        public Instant getStarted() {
            return started;
        }

        /**
         * Returns when the run ended.
         *
         * @return the time; {@code null} while running
         */
        public Instant getFinished() {
            return finished;
        }

        /**
         * Returns the applications with their steps.
         *
         * @return the applications in the order of the run
         */
        public List<Step> getApplications() {
            synchronized (applications) {
                return new ArrayList<>(applications.values());
            }
        }

        /**
         * Returns the commit or why there is none.
         *
         * @return the outcome of recording; {@code null} if not recorded
         */
        public RecordResult getRecorded() {
            return recorded;
        }

        /**
         * Returns why the run itself failed.
         *
         * @return the message; {@code null} without
         */
        public String getProblem() {
            return problem;
        }

        /**
         * Returns how the system overview of the run ended.
         *
         * @return the outcome; {@code null} while running or if the run made no overview, e.g. of selected
         *         applications
         */
        public SystemStep getSystem() {
            return system;
        }

        /**
         * Tells whether the outputs are being recorded as a commit, after the applications are done.
         *
         * @return {@code true} while the commit runs
         */
        public boolean isRecording() {
            return recording;
        }

        Step application(final String name) {
            synchronized (applications) {
                return applications.computeIfAbsent(name, key -> new Step(id, key));
            }
        }

        void end(final String outcome, final RecordResult commit) {
            this.recorded = commit;
            this.finished = Instant.now();
            this.result = outcome;
            this.recording = false;
        }
    }

    /**
     * How the system overview of a run ended.
     *
     * @param result  {@code success} if it was made, {@code failed} if not, so that an earlier one stays
     * @param message why it failed, with the code of the error if it has one, as the command line names it;
     *                {@code null} after success
     */
    record SystemStep(String result, String message) {

        /**
         * The outcome of an overview.
         *
         * @param overview the result of the overview; {@code null} if none was made
         * @return the outcome; {@code null} if the run made no overview
         */
        static SystemStep of(final SystemResult overview) {
            if (overview == null || overview.skipped()) {
                return null;
            }
            return overview.failure() == null ? new SystemStep("success", null)
                : new SystemStep("failed", overview.failure());
        }

        /**
         * Tells whether the overview was made.
         *
         * @return {@code true} after success
         */
        boolean successful() {
            return "success".equals(result);
        }
    }

    /**
     * Where an application of a run stands.
     */
    static final class Step {

        private final String run;
        private final String application;
        private volatile String step = "WAITING";
        private volatile String line;
        private volatile String result;
        private volatile String failureStage;
        private volatile String failure;
        private volatile int errors;
        private volatile int warnings;
        private volatile boolean context;
        private volatile String buildLog;
        private volatile boolean built;
        private volatile String basis;
        private volatile Instant started;
        private volatile Instant finished;
        private final List<PhaseTime> phases = new ArrayList<>();
        private volatile Integer done;
        private volatile Integer total;
        private volatile String item;
        private long published;

        Step(final String run, final String application) {
            this.run = run;
            this.application = application;
        }

        /** The application starts. */
        void start() {
            step = "START";
            started = Instant.now();
        }

        /** A step of the application begins: the one before ends, the counts start anew. */
        void begin(final WorkspaceProgress.Step phase) {
            step = phase.name();
            synchronized (phases) {
                endPhase();
                phases.add(new PhaseTime(phase.name(), Instant.now(), null));
            }
            done = null;
            total = null;
            item = null;
        }

        /**
         * Counts the items of the current step.
         *
         * @return {@code true} if the browser should hear of it: at the end, and otherwise at most every
         *     {@value FullRuns#PROGRESS_MILLIS} ms
         */
        synchronized boolean worked(final int count, final int all, final String current) {
            done = count;
            total = all;
            item = current;
            final long now = System.nanoTime();
            if (count >= all || now - published >= PROGRESS_MILLIS * 1_000_000L) {
                published = now;
                return true;
            }
            return false;
        }

        private void endPhase() {
            if (!phases.isEmpty() && phases.getLast().finished() == null) {
                final PhaseTime last = phases.removeLast();
                phases.add(new PhaseTime(last.step(), last.started(), Instant.now()));
            }
        }

        void finished(final ApplicationResult outcome, final Path base) {
            if (!"DONE".equals(step) || finished == null) {
                finished = Instant.now();
            }
            synchronized (phases) {
                endPhase();
            }
            done = null;
            total = null;
            item = null;
            step = "DONE";
            if (outcome.outputDirectory() != null && base != null) {
                final Path log = outcome.outputDirectory().resolve(BUILD_LOG)
                    .toAbsolutePath().normalize();
                if (log.startsWith(base) && Files.isRegularFile(log)) {
                    buildLog = base.relativize(log).toString().replace('\\', '/');
                }
            }
            result = outcome.failed() ? "failed" : "success";
            if (outcome.failed()) {
                failureStage = outcome.failure().stage().name();
                failure = outcome.failure().message();
            }
            errors = (int) outcome.errorCount();
            warnings = (int) outcome.warningCount();
            basis = outcome.failed() ? null : outcome.fromSources() ? SOURCES : CLASSES;
        }

        /**
         * Returns the identifier of the run.
         *
         * @return the identifier
         */
        public String getRun() {
            return run;
        }

        /**
         * Returns the name of the application.
         *
         * @return the name
         */
        public String getApplication() {
            return application;
        }

        /**
         * Returns the current step.
         *
         * @return {@code WAITING}, {@code START}, {@code BUILD}, {@code RESOLUTION}, {@code ANALYSIS}, {@code OUTPUT}
         *     or {@code DONE}
         */
        public String getStep() {
            return step;
        }

        /**
         * Returns the last line of the build.
         *
         * @return the line; {@code null} without
         */
        public String getLine() {
            return line;
        }

        /**
         * Returns the result.
         *
         * @return {@code success} or {@code failed}; {@code null} while running
         */
        public String getResult() {
            return result;
        }

        /**
         * Returns the step that failed.
         *
         * @return the step; {@code null} without failure
         */
        public String getFailureStage() {
            return failureStage;
        }

        /**
         * Returns the cause of a failure.
         *
         * @return the cause; {@code null} without failure
         */
        public String getFailure() {
            return failure;
        }

        /**
         * Returns what was analysed.
         *
         * @return {@code classes} or {@code sources}; {@code null} until done or after a failure
         */
        public String getBasis() {
            return basis;
        }

        /**
         * Returns the build log of the application.
         *
         * @return the path below the folder of the workspace, with slashes; {@code null} without
         */
        public String getBuildLog() {
            return buildLog;
        }

        /**
         * Returns whether the application was built in this run.
         *
         * @return {@code false} if it has no build or the run took the classes as they are
         */
        public boolean isBuilt() {
            return built;
        }

        /**
         * Returns whether the application is not selected for the run and only read, without build and without
         * outputs, so that the use cases of the selected ones continue into it.
         *
         * @return {@code true} for an application read for the continuations
         */
        public boolean isContext() {
            return context;
        }

        /**
         * Returns the error findings.
         *
         * @return the number
         */
        public int getErrors() {
            return errors;
        }

        /**
         * Returns when the application started.
         *
         * @return the time; {@code null} while waiting
         */
        public Instant getStarted() {
            return started;
        }

        /**
         * Returns when the application was done.
         *
         * @return the time; {@code null} before
         */
        public Instant getFinished() {
            return finished;
        }

        /**
         * Returns the steps begun so far with their times.
         *
         * @return the steps in their order
         */
        public List<PhaseTime> getPhases() {
            synchronized (phases) {
                return List.copyOf(phases);
            }
        }

        /**
         * Returns the items of the current step done.
         *
         * @return the number; {@code null} where the step does not count
         */
        public Integer getDone() {
            return done;
        }

        /**
         * Returns all items of the current step.
         *
         * @return the number; {@code null} where the step does not count
         */
        public Integer getTotal() {
            return total;
        }

        /**
         * Returns the item the current step is working on.
         *
         * @return the item; {@code null} without
         */
        public String getItem() {
            return item;
        }

        /**
         * Returns the warning findings.
         *
         * @return the number
         */
        public int getWarnings() {
            return warnings;
        }
    }

    /**
     * A step of an application with its times.
     *
     * @param step     the step
     * @param started  when it began
     * @param finished when it ended; {@code null} while it runs
     */
    record PhaseTime(String step, Instant started, Instant finished) {
    }
}
