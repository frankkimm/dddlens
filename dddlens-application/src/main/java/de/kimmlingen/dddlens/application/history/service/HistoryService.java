package de.kimmlingen.dddlens.application.history.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.history.port.out.HistoryPort;
import de.kimmlingen.dddlens.application.recording.port.out.RecordingPort;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.history.Metrics;
import de.kimmlingen.dddlens.domain.history.MetricsCalculator;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.ToIntFunction;

/**
 * The history of an application or of the whole workspace from the Git repository of the workspace: every commit
 * that changed a model export, whoever made it, with the key figures read from the exports of that commit.
 */
public class HistoryService {

    /** No history: the workspace is not in a Git repository. */
    public static final String NO_REPOSITORY = "NO_REPOSITORY";

    /** No history: Git ignores the output folders. */
    public static final String IGNORED = "IGNORED";

    /** No history: no commit changed a model export yet. */
    public static final String EMPTY = "EMPTY";

    private final StateSnapshotService states;
    private final HistoryPort history;
    private final RecordingPort recording;
    private final MetricsCalculator calculator = new MetricsCalculator();

    /**
     * Creates the service.
     *
     * @param states    the workspace in its recorded states
     * @param history   the commits that changed a file
     * @param recording the uncommitted changes
     */
    public HistoryService(final StateSnapshotService states, final HistoryPort history,
            final RecordingPort recording) {
        this.states = Objects.requireNonNull(states, "states");
        this.history = Objects.requireNonNull(history, "history");
        this.recording = Objects.requireNonNull(recording, "recording");
    }

    /**
     * Returns a page of the history.
     *
     * @param application name of the application; {@code null} for the whole workspace
     * @param skip        states to leave out, for the next page
     * @param limit       states of the page
     * @return the states, newest first, the working state on top of the first page if it is not committed
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application
     */
    public View.History history(final String application, final int skip, final int limit) {
        final WorkspaceSnapshot current = states.current();
        final List<LoadedApplication> applications = applications(current, application);
        final ElementRef subject = application == null ? new ElementRef(ElementRef.Kind.SYSTEM, null, "system",
            current.name()) : ElementRef.application(application);
        final List<View.HistoryEntry> entries = new ArrayList<>();
        final Optional<Path> repository = states.repository();
        if (repository.isEmpty()) {
            if (skip == 0) {
                working(applications).ifPresent(entries::add);
            }
            return new View.History(subject, null, NO_REPOSITORY, entries, false);
        }
        final Path root = repository.get();
        final List<String> paths = new ArrayList<>();
        applications.forEach(loaded -> paths.addAll(states.exportPaths(root, loaded.application())));
        if (application == null) {
            paths.add(states.systemPath(root));
        }
        if (skip == 0 && !recording.changes(root, paths.stream().map(root::resolve).toList()).isEmpty()) {
            working(applications).ifPresent(entries::add);
        }
        final List<HistoryPort.Commit> commits = history.log(root, paths, limit + 1, skip);
        for (final HistoryPort.Commit commit : commits.subList(0, Math.min(limit, commits.size()))) {
            entries.add(entry(root, commit, applications));
        }
        return new View.History(subject, root.toString(), entries.isEmpty() && skip == 0
            ? reason(root, applications) : null, entries, commits.size() > limit);
    }

    private String reason(final Path root, final List<LoadedApplication> applications) {
        final boolean ignored = applications.stream().allMatch(loaded -> history.ignored(root,
            states.exportPaths(root, loaded.application()).getFirst()));
        return ignored && !applications.isEmpty() ? IGNORED : EMPTY;
    }

    private Optional<View.HistoryEntry> working(final List<LoadedApplication> applications) {
        final List<ExportedModel> models = applications.stream().map(LoadedApplication::model)
            .filter(Objects::nonNull).toList();
        if (models.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new View.HistoryEntry(StateSnapshotService.WORKING, null, null, null,
            applications.size() == 1 ? project(models.getFirst().application()) : null, figures(models), null));
    }

    private View.HistoryEntry entry(final Path root, final HistoryPort.Commit commit,
            final List<LoadedApplication> applications) {
        final List<ExportedModel> models = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        for (final LoadedApplication loaded : applications) {
            try {
                states.read(root, commit.id(), loaded.application()).ifPresent(read -> models.add(read.model()));
            } catch (final DddlensException unreadable) {
                problems.add(loaded.name() + ": " + unreadable.getMessage());
            }
        }
        final String project = applications.size() == 1 && models.size() == 1
            ? project(models.getFirst().application()) : null;
        final boolean readable = problems.isEmpty() && !models.isEmpty();
        return new View.HistoryEntry(commit.id(), commit.time(), commit.author(), commit.subject(), project,
            readable ? figures(models) : null, readable ? null : problems.isEmpty() ? "no model export"
                : String.join("; ", problems));
    }

    private View.Figures figures(final List<ExportedModel> models) {
        final List<Metrics> metrics = models.stream().map(calculator::calculate).toList();
        final Map<String, Integer> findings = new TreeMap<>();
        metrics.forEach(each -> each.findings().forEach((severity, count) -> findings.merge(severity, count,
            Integer::sum)));
        return new View.Figures(metrics.size(), sum(metrics, Metrics::types), sum(metrics, Metrics::withoutRole),
            new TreeMap<>(findings), sum(metrics, Metrics::aggregates),
            metrics.stream().mapToInt(Metrics::largestAggregate).max().orElse(0),
            sum(metrics, Metrics::aggregateTypes), sum(metrics, Metrics::ports), sum(metrics, Metrics::adapters),
            sum(metrics, Metrics::useCases), sum(metrics, Metrics::interfaces));
    }

    private static int sum(final List<Metrics> metrics, final ToIntFunction<Metrics> figure) {
        return metrics.stream().mapToInt(figure).sum();
    }

    private static String project(final ExportedApplication application) {
        if (application.revisionCommit() != null) {
            final String commit = application.revisionCommit();
            return commit.substring(0, Math.min(7, commit.length())) + (application.revisionDirty() ? "+" : "");
        }
        return application.version();
    }

    private static List<LoadedApplication> applications(final WorkspaceSnapshot snapshot, final String name) {
        if (name == null) {
            return List.copyOf(snapshot.applications().values());
        }
        return List.of(snapshot.application(name).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown application " + name)));
    }
}
