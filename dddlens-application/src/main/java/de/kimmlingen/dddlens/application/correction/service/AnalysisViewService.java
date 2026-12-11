package de.kimmlingen.dddlens.application.correction.service;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.QuickRunOutputs;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.analysis.ClassProposal;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.RoleDeviation;
import de.kimmlingen.dddlens.domain.analysis.RuleProposal;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Runs the analysis of an application for the web UI and keeps its last result per application for this session;
 * the configuration changes only when the user adopts a proposal.
 */
public class AnalysisViewService {

    private static final RunOptions WITHOUT_BUILD = new RunOptions(true, false, null, null);

    private final WorkspaceSnapshotService snapshots;
    private final WorkspacePreparationService preparation;
    private final AnalysisService analysis;
    private final Map<String, Result> results = new HashMap<>();

    /**
     * Creates the service.
     *
     * @param snapshots   the open workspace
     * @param preparation resolution of an application without build
     * @param analysis    the shared analysis flow
     */
    public AnalysisViewService(final WorkspaceSnapshotService snapshots,
            final WorkspacePreparationService preparation, final AnalysisService analysis) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
    }

    /**
     * Analyses an application without build and keeps the result.
     *
     * @param application name of the application
     * @return the result
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_INPUT} without configuration or if it cannot be
     *                          resolved
     */
    public View.Analysis run(final String application) {
        final WorkspaceSnapshot snapshot = snapshot();
        final LoadedApplication loaded = snapshot.application(application)
            .orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + application));
        final Path configFile = loaded.application().configFile();
        if (configFile == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + application
                + " has no configuration to compare the analysis with.");
        }
        try (Preparation prepared = preparation.prepare(loaded.application(), snapshot.workspace().checkouts(),
                WITHOUT_BUILD, PreparationProgress.NONE)) {
            if (prepared.failed()) {
                throw new DddlensException(DddlensException.INVALID_INPUT, prepared.failure().message());
            }
            final Path directory = QuickRunOutputs.directory(snapshot.workspace().file(), application)
                .resolveSibling(application + "-analysis");
            final AnalysisOutcome outcome = analysis.analyze(prepared.input(), configFile, directory,
                AnalysisOptions.DEFAULT).outcome();
            final Result result = new Result(outcome, Instant.now());
            synchronized (results) {
                results.put(application, result);
            }
            return view(application, result);
        }
    }

    /**
     * Returns the last result of an application.
     *
     * @param application name of the application
     * @return the result; not run yet if there is none in this session
     */
    public View.Analysis view(final String application) {
        final Result result;
        synchronized (results) {
            result = results.get(application);
        }
        return result == null ? new View.Analysis(ElementRef.application(application), false, null, null, null,
            List.of(), List.of(), null) : view(application, result);
    }

    /**
     * Returns what the last analysis of an application proposes for a type.
     *
     * @param application name of the application
     * @param type        qualified name of the type
     * @return the proposal; empty without analysis or proposal
     */
    public Optional<View.Proposal> proposal(final String application, final String type) {
        final Result result;
        synchronized (results) {
            result = results.get(application);
        }
        return result == null ? Optional.empty() : proposal(result.outcome(), TypeRef.of(type));
    }

    private View.Analysis view(final String application, final Result result) {
        final AnalysisOutcome outcome = result.outcome();
        final ComparisonResult comparison = outcome.comparison();
        final List<View.Deviation> deviations = comparison == null ? List.of() : comparison.deviations().stream()
            .map(deviation -> deviation(application, outcome, deviation)).toList();
        final List<View.ProposedRule> rules = outcome.proposal().rules().stream()
            .map(rule -> new View.ProposedRule(rule.id(), rule.packagePattern(), names(rule.roles()),
                rule.matches().size(), rule.confidence().name(), rule.kind() == null ? null
                    : rule.kind().name().toLowerCase(Locale.ROOT).replace("abstract_class", "abstract"),
                rule.nameSuffix(), rule.supertype() == null ? null : rule.supertype().qualifiedName(), rule.priority(),
                rule.query())).toList();
        return new View.Analysis(ElementRef.application(application), true, outcome.proposal().selectedProfile(),
            outcome.proposal().status().name(), comparison == null ? null : comparison.agreement(), deviations, rules,
            result.finished());
    }

    private static View.Deviation deviation(final String application, final AnalysisOutcome outcome,
            final RoleDeviation deviation) {
        final Optional<View.Proposal> proposal = proposal(outcome, deviation.type());
        final String source = deviation.existing().source();
        return new View.Deviation(ElementRef.type(application, deviation.type().qualifiedName()),
            names(deviation.existing().roles()), source, proposal.orElse(new View.Proposal(
                names(deviation.proposed().roles()), Map.of(), null, List.of(), null)),
            source != null && source.startsWith("classes"));
    }

    private static Optional<View.Proposal> proposal(final AnalysisOutcome outcome, final TypeRef type) {
        for (final ClassProposal single : outcome.proposal().classes()) {
            if (single.type().equals(type)) {
                return Optional.of(new View.Proposal(names(single.roles()), details(single.details()),
                    single.confidence().name(), evidence(single.evidence()), null));
            }
        }
        for (final RuleProposal rule : outcome.proposal().rules()) {
            if (rule.matches().contains(type)) {
                return Optional.of(new View.Proposal(names(rule.roles()), Map.of(), rule.confidence().name(),
                    evidence(rule.evidence()), rule.id()));
            }
        }
        return Optional.empty();
    }

    private static Map<String, String> details(final RoleDetails details) {
        final Map<String, String> values = new TreeMap<>();
        if (details.identityField() != null) {
            values.put("identity", details.identityField());
        }
        if (details.aggregate() != null) {
            values.put("aggregate", details.aggregate().qualifiedName());
        }
        return values;
    }

    private static List<String> evidence(final List<Evidence> evidence) {
        return evidence.stream().map(sign -> sign.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ')
            + ": " + sign.value() + (sign.detail() == null || sign.detail().isEmpty() ? "" : " (" + sign.detail()
            + ")")).toList();
    }

    private static List<String> names(final List<Role> roles) {
        return roles.stream().map(Role::name).toList();
    }

    private WorkspaceSnapshot snapshot() {
        return snapshots.current().orElseThrow(() -> new DddlensException(DddlensException.INVALID_WORKSPACE,
            "No workspace is open"));
    }

    /**
     * A finished analysis.
     *
     * @param outcome  what it found
     * @param finished when it ended
     */
    private record Result(AnalysisOutcome outcome, Instant finished) {
    }
}
