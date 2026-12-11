package de.kimmlingen.dddlens.adapter.in.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

/**
 * Runs the quick runs after corrections in the background: at most one per application at a time; a correction
 * saved while one runs lets it run once more afterwards, so that the last state of the file wins. Start and end are
 * published as events.
 */
final class RunRegistry implements AutoCloseable {

    /** Event when a run starts. */
    static final String STAGE = "run.stage";

    /** Event when a run ends. */
    static final String FINISHED = "run.finished";

    private final UiUseCases useCases;
    private final BiConsumer<String, String> events;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, Boolean> running = new HashMap<>();

    /**
     * Creates the registry.
     *
     * @param useCases the use cases
     * @param events   receiver of events by name and JSON data
     */
    RunRegistry(final UiUseCases useCases, final BiConsumer<String, String> events) {
        this.useCases = Objects.requireNonNull(useCases, "useCases");
        this.events = Objects.requireNonNull(events, "events");
    }

    /**
     * Starts a quick run of an application, or lets the running one run once more.
     *
     * @param application name of the application
     */
    void quick(final String application) {
        synchronized (running) {
            if (running.containsKey(application)) {
                running.put(application, true);
                return;
            }
            running.put(application, false);
        }
        executor.submit(() -> loop(application));
    }

    /**
     * Tells whether a quick run of an application is running or due.
     *
     * @param application name of the application
     * @return {@code true} while one runs
     */
    boolean active(final String application) {
        synchronized (running) {
            return running.containsKey(application);
        }
    }

    /**
     * Reads the types of every application of the open workspace in the background, one after the other, so that
     * the first preview of rules and parts does not wait for it; failures are left to the view.
     */
    void prepare() {
        executor.submit(() -> {
            try {
                final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
                for (final var card : status.applications()) {
                    if (card.metrics() != null) {
                        prepare(card.ref().id());
                    }
                }
            } catch (final RuntimeException e) {
                // no workspace or an invalid one: the views report it
            }
        });
    }

    private void prepare(final String application) {
        try {
            useCases.loadConfiguration().execute(application);
        } catch (final RuntimeException e) {
            // e.g. an application that cannot be resolved without build: its view reports it
        }
    }

    private void loop(final String application) {
        boolean again = true;
        while (again) {
            run(application);
            synchronized (running) {
                again = Boolean.TRUE.equals(running.get(application));
                if (again) {
                    running.put(application, false);
                } else {
                    running.remove(application);
                }
            }
        }
    }

    private void run(final String application) {
        final Map<String, Object> started = new LinkedHashMap<>();
        started.put("kind", "quick");
        started.put("application", application);
        started.put("stage", "ANALYSIS");
        publish(STAGE, started);
        final Map<String, Object> finished = new LinkedHashMap<>();
        finished.put("kind", "quick");
        finished.put("application", application);
        try {
            final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
            final QuickRunUseCase.Result result = useCases.quickRun().execute(new QuickRunUseCase.Command(
                Path.of(status.file()), application));
            finished.put("result", result.successful() ? "success" : "failed");
            finished.put("stage", result.stage());
            finished.put("message", result.message());
            finished.put("errors", result.errors());
            finished.put("warnings", result.warnings());
            finished.put("millis", result.duration().toMillis());
        } catch (final RuntimeException e) {
            finished.put("result", "failed");
            finished.put("stage", "GENERATION");
            finished.put("message", String.valueOf(e.getMessage()));
        }
        publish(FINISHED, finished);
    }

    private void publish(final String name, final Map<String, Object> data) {
        try {
            events.accept(name, json.writeValueAsString(data));
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("event cannot be written", e);
        }
    }

    /**
     * Stops taking new runs; running ones end on their own.
     */
    @Override
    public void close() {
        executor.shutdown();
    }
}
