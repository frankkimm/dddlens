package de.kimmlingen.dddlens.application.analysis.port.in;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Analyses one application and proposes its configuration.
 *
 * @param input             class directories, archives and class path of the application
 * @param configFile        where the normal run looks for the configuration; written only if it does not exist
 * @param analysisDirectory folder of report, export and proposal, e.g. {@code target/dddlens/analysis}
 * @param options           profile, base package and language
 */
public record AnalyzeApplicationCommand(AnalysisInput input, Path configFile, Path analysisDirectory,
        AnalysisOptions options) {

    /**
     * Validates the command.
     *
     * @param input             not {@code null}
     * @param configFile        not {@code null}
     * @param analysisDirectory not {@code null}
     * @param options           {@code null} becomes the defaults
     */
    public AnalyzeApplicationCommand {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(configFile, "configFile");
        Objects.requireNonNull(analysisDirectory, "analysisDirectory");
        options = options == null ? AnalysisOptions.DEFAULT : options;
    }
}
