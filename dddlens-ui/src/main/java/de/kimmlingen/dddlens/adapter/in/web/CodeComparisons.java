package de.kimmlingen.dddlens.adapter.in.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import io.javalin.http.ConflictResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

/**
 * Comparisons of two states of the code of an application, one at a time, run in the background: both states are
 * documented in their copies, then the browser opens them in the comparison mode as the states
 * {@code code:<application>:<commit>}.
 */
final class CodeComparisons implements AutoCloseable {

    /** Event when a comparison reaches a step. */
    static final String STEP = "compare.step";

    /** Event when a comparison ends. */
    static final String FINISHED = "compare.finished";

    /** Lines of a build kept for the page. */
    private static final int LINES = 8;

    private final UiUseCases useCases;
    private final BiConsumer<String, String> events;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ObjectMapper json = new ObjectMapper();
    private Comparison current;

    /**
     * Creates the registry.
     *
     * @param useCases the use cases
     * @param events   receiver of events by name and JSON data
     */
    CodeComparisons(final UiUseCases useCases, final BiConsumer<String, String> events) {
        this.useCases = Objects.requireNonNull(useCases, "useCases");
        this.events = Objects.requireNonNull(events, "events");
    }

    /**
     * Starts a comparison.
     *
     * @param application name of the application
     * @param from        older state: branch, tag or commit
     * @param to          newer state; {@code null} for what the project directory has checked out
     * @param build       {@code false} to take the classes as they are
     * @param source      {@code sources} to compile the sources without build; {@code null} or {@code classes}
     * @return the state of the started comparison
     * @throws ConflictResponse if a comparison is going on
     */
    synchronized Comparison start(final String application, final String from, final String to, final boolean build,
            final String source) {
        if (useCases.compareCodeStates() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Comparing states of the code is not offered");
        }
        if (current != null && current.isRunning()) {
            throw new ConflictResponse("A comparison is going on; wait for it.");
        }
        final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
        final Path workspace = Path.of(status.file()).toAbsolutePath().normalize();
        final boolean sources = FullRuns.SOURCES.equals(source);
        final RunOptions options = build && !sources ? RunOptions.DEFAULT
            : new RunOptions(true, false, null, null, sources ? SourceSelection.SOURCES : SourceSelection.CLASSES,
                null, true);
        current = new Comparison(UUID.randomUUID().toString(), application, from, blank(to) ? null : to.strip());
        final Comparison comparison = current;
        executor.submit(() -> execute(comparison, workspace, options));
        return comparison;
    }

    /**
     * Returns the last comparison.
     *
     * @return the comparison; {@code null} if none ran since the start
     */
    synchronized Comparison current() {
        return current;
    }

    private void execute(final Comparison comparison, final Path workspace, final RunOptions options) {
        try {
            final CodeStatesDiff diff = useCases.compareCodeStates().execute(new CompareCodeStatesCommand(workspace,
                comparison.application, comparison.from, comparison.to, options, Set.of(), null,
                new WorkspaceProgress() {
                    @Override
                    public void applicationStarted(final String label) {
                        comparison.startState(label);
                        publish(STEP, comparison);
                    }

                    @Override
                    public void stepStarted(final String application, final Step step) {
                        comparison.reach(step);
                        publish(STEP, comparison);
                    }

                    @Override
                    public void buildActivity(final String application, final String line) {
                        comparison.line = line;
                    }

                    @Override
                    public void buildOutputLine(final String application, final String line) {
                        comparison.addLine(line);
                    }
                }));
            comparison.fromState = StateSnapshotService.CODE + comparison.application + ":" + diff.from().commit();
            comparison.toState = diff.to() == null ? comparison.fromState
                : StateSnapshotService.CODE + comparison.application + ":" + diff.to().commit();
            comparison.same = diff.sameCommit();
            comparison.finish(diff.from().reused(), diff.to() != null && diff.to().reused());
            comparison.result = "success";
        } catch (final RuntimeException e) {
            comparison.problem = String.valueOf(e.getMessage());
            comparison.finish(false, false);
            comparison.result = "failed";
        }
        publish(FINISHED, comparison);
    }

    private void publish(final String name, final Object data) {
        try {
            events.accept(name, json.writeValueAsString(data));
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("event cannot be written", e);
        }
    }

    private static boolean blank(final String text) {
        return text == null || text.isBlank();
    }

    /**
     * Stops taking new comparisons and interrupts a running one.
     */
    @Override
    public void close() {
        executor.shutdownNow();
    }

    /**
     * Progress of one state: which step it reached.
     */
    static final class StateProgress {

        private final String label;
        private volatile String step = "copy";
        private volatile boolean built;
        private volatile boolean reused;

        StateProgress(final String label) {
            this.label = label;
        }

        void reach(final WorkspaceProgress.Step reached) {
            step = reached.name().toLowerCase(Locale.ROOT);
            built |= reached == WorkspaceProgress.Step.BUILD;
        }

        void done() {
            step = "done";
        }

        boolean untouched() {
            return !built;
        }

        /**
         * Returns the application and commit.
         *
         * @return the label
         */
        public String getLabel() {
            return label;
        }

        /**
         * Returns the step reached.
         *
         * @return {@code copy}, {@code build}, {@code resolution}, {@code analysis} or {@code done}
         */
        public String getStep() {
            return step;
        }

        /**
         * Tells whether the state was built.
         *
         * @return {@code true} if a build ran
         */
        public boolean isBuilt() {
            return built;
        }

        /**
         * Tells whether the outputs of an earlier comparison were taken.
         *
         * @return {@code true} if nothing was built or analysed again
         */
        public boolean isReused() {
            return reused;
        }
    }

    /**
     * State of a comparison, written by its thread and read by requests.
     */
    static final class Comparison {

        private final String id;
        private final String application;
        private final String from;
        private final String to;
        private volatile String step;
        private volatile String line;
        private volatile String result;
        private volatile String problem;
        private volatile String fromState;
        private volatile String toState;
        private volatile boolean same;
        private final String startedAt = Instant.now().toString();
        private volatile String finishedAt;
        private volatile boolean comparing;
        private final List<StateProgress> states = new CopyOnWriteArrayList<>();
        private final List<String> lines = new CopyOnWriteArrayList<>();

        Comparison(final String id, final String application, final String from, final String to) {
            this.id = id;
            this.application = application;
            this.from = from;
            this.to = to;
        }

        /** A state starts: the one before is done. */
        void startState(final String label) {
            states.forEach(StateProgress::done);
            states.add(new StateProgress(label));
            lines.clear();
            step = label;
        }

        /** The current state, or the comparison, reaches a step. */
        void reach(final WorkspaceProgress.Step reached) {
            if (reached == WorkspaceProgress.Step.OUTPUT) {
                states.forEach(StateProgress::done);
                comparing = true;
            } else if (!states.isEmpty()) {
                states.getLast().reach(reached);
            }
        }

        /** Keeps the last lines of a build. */
        void addLine(final String text) {
            lines.add(text);
            while (lines.size() > LINES) {
                lines.removeFirst();
            }
        }

        /** Marks the end; a state documented before is marked as taken over. */
        void finish(final boolean fromReused, final boolean toReused) {
            if (!states.isEmpty()) {
                states.getFirst().reused = fromReused && states.getFirst().untouched();
                states.getLast().reused = states.size() > 1 ? toReused && states.getLast().untouched()
                    : states.getLast().reused;
            }
            states.forEach(StateProgress::done);
            comparing = false;
            finishedAt = Instant.now().toString();
        }

        /**
         * Returns when it started.
         *
         * @return the time
         */
        public String getStartedAt() {
            return startedAt;
        }

        /**
         * Returns when it ended.
         *
         * @return the time; {@code null} while running
         */
        public String getFinishedAt() {
            return finishedAt;
        }

        /**
         * Tells whether both exports are being compared.
         *
         * @return {@code true} in the last step
         */
        public boolean isComparing() {
            return comparing;
        }

        /**
         * Returns the states documented so far.
         *
         * @return the states with their steps
         */
        public List<StateProgress> getStates() {
            return List.copyOf(states);
        }

        /**
         * Returns the last lines of the running build.
         *
         * @return the lines, the newest last
         */
        public List<String> getLines() {
            return List.copyOf(lines);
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
         * Returns the application.
         *
         * @return its name
         */
        public String getApplication() {
            return application;
        }

        /**
         * Returns the older state as given.
         *
         * @return branch, tag or commit
         */
        public String getFrom() {
            return from;
        }

        /**
         * Returns the newer state as given.
         *
         * @return branch, tag or commit; {@code null} for what the project directory has checked out
         */
        public String getTo() {
            return to;
        }

        /**
         * Tells whether the comparison is going on.
         *
         * @return {@code true} until it ended
         */
        public boolean isRunning() {
            return result == null;
        }

        /**
         * Returns what is being documented.
         *
         * @return application and commit; {@code null} before the first
         */
        public String getStep() {
            return step;
        }

        /**
         * Returns the last line of a build.
         *
         * @return the line or {@code null}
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
         * Returns why it failed.
         *
         * @return the message or {@code null}
         */
        public String getProblem() {
            return problem;
        }

        /**
         * Returns the older state for the comparison mode.
         *
         * @return {@code code:<application>:<commit>} or {@code null}
         */
        public String getFromState() {
            return fromState;
        }

        /**
         * Returns the newer state for the comparison mode.
         *
         * @return {@code code:<application>:<commit>} or {@code null}
         */
        public String getToState() {
            return toState;
        }

        /**
         * Tells whether both states name the same commit.
         *
         * @return {@code true} if there is nothing to compare
         */
        public boolean isSame() {
            return same;
        }
    }
}
