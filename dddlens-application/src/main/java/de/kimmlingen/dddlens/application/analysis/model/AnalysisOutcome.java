package de.kimmlingen.dddlens.application.analysis.model;

import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import java.util.Objects;

/**
 * Everything report and export of an analysis show.
 *
 * @param proposal             the proposed configuration with the result of the self-check
 * @param comparison           agreement with the existing configuration, {@code null} without a comparison
 * @param existingProblem      why the existing configuration could not be compared, {@code null} if it could or
 *                             there is none
 * @param configurationFile    path of the written configuration relative to the folder of the analysis,
 *                             {@code null} if none was written
 * @param proposalFile         path of the written proposal relative to the folder of the analysis, {@code null} if
 *                             none was written
 * @param writingUseCaseFound  {@code true} if the proposal has a writing use case, which gets a sequence diagram
 *                             without further settings
 * @param provenance           application and dddlens version
 * @param options              options of the analysis
 * @param basis                where the classes came from
 * @param conventions          what the conventions did with the existing configuration, e.g. its entries that can be
 *                             left out
 */
public record AnalysisOutcome(ConfigurationProposal proposal, ComparisonResult comparison, String existingProblem,
        String configurationFile, String proposalFile, boolean writingUseCaseFound, Provenance provenance,
        AnalysisOptions options, InputBasis basis, ConventionReport conventions) {

    /**
     * Validates the outcome.
     *
     * @param proposal            not {@code null}
     * @param comparison          any
     * @param existingProblem     any
     * @param configurationFile   any
     * @param proposalFile        any
     * @param writingUseCaseFound any
     * @param provenance          {@code null} becomes unknown
     * @param options             {@code null} becomes the defaults
     * @param basis               {@code null} becomes {@link InputBasis#REPOSITORY}
     * @param conventions         {@code null} becomes nothing to report
     */
    public AnalysisOutcome {
        Objects.requireNonNull(proposal, "proposal");
        conventions = conventions == null ? ConventionReport.NONE : conventions;
        provenance = provenance == null ? Provenance.UNKNOWN : provenance;
        options = options == null ? AnalysisOptions.DEFAULT : options;
        basis = basis == null ? InputBasis.REPOSITORY : basis;
    }

    /**
     * Creates an outcome of classes resolved as before.
     *
     * @param proposal            the proposal
     * @param comparison          comparison or {@code null}
     * @param existingProblem     problem or {@code null}
     * @param configurationFile   written configuration or {@code null}
     * @param proposalFile        written proposal or {@code null}
     * @param writingUseCaseFound whether a writing use case was found
     * @param provenance          application and dddlens version
     * @param options             options
     */
    public AnalysisOutcome(final ConfigurationProposal proposal, final ComparisonResult comparison,
            final String existingProblem, final String configurationFile, final String proposalFile,
            final boolean writingUseCaseFound, final Provenance provenance, final AnalysisOptions options) {
        this(proposal, comparison, existingProblem, configurationFile, proposalFile, writingUseCaseFound, provenance,
            options, null, null);
    }

    /**
     * Creates an outcome without a report of the conventions.
     *
     * @param proposal            the proposal
     * @param comparison          comparison or {@code null}
     * @param existingProblem     problem or {@code null}
     * @param configurationFile   written configuration or {@code null}
     * @param proposalFile        written proposal or {@code null}
     * @param writingUseCaseFound whether a writing use case was found
     * @param provenance          application and dddlens version
     * @param options             options
     * @param basis               where the classes came from
     */
    public AnalysisOutcome(final ConfigurationProposal proposal, final ComparisonResult comparison,
            final String existingProblem, final String configurationFile, final String proposalFile,
            final boolean writingUseCaseFound, final Provenance provenance, final AnalysisOptions options,
            final InputBasis basis) {
        this(proposal, comparison, existingProblem, configurationFile, proposalFile, writingUseCaseFound, provenance,
            options, basis, null);
    }
}
