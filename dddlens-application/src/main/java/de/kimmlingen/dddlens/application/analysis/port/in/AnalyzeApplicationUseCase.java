package de.kimmlingen.dddlens.application.analysis.port.in;

/**
 * Proposes the configuration of one application from its classes: chooses the architecture profile, condenses the
 * proposed roles into rules, checks the proposal like a later run and writes configuration, report and export. An
 * existing configuration is never changed; the proposal then goes next to the report, with a comparison.
 */
public interface AnalyzeApplicationUseCase {

    /**
     * Analyses the application.
     *
     * @param command input, files and options
     * @return status, profile, written files and agreement
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} for an unknown profile or a
     *     base package that cannot be determined, or from the ports
     */
    AnalysisResult execute(AnalyzeApplicationCommand command);
}
