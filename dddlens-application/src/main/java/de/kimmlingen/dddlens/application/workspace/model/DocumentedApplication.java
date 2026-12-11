package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * What the run of one application of a workspace leaves for the continuation of its use case views into the other
 * applications.
 *
 * @param model    the model with its configuration
 * @param input    class input of the run
 * @param output   output directory
 * @param findings findings of the run
 * @param views    views of the use cases
 * @param generated what the run wrote; {@code null} if unknown
 */
public record DocumentedApplication(BuiltModel model, AnalysisInput input, Path output, List<Finding> findings,
        List<UseCaseView> views, GeneratedOutput generated) {

    /**
     * Validates the components and copies the lists.
     *
     * @param model    model; required
     * @param input    input; required
     * @param output   output directory; required
     * @param findings findings or {@code null}
     * @param views    views or {@code null}
     * @param generated output or {@code null}
     */
    public DocumentedApplication {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(output, "output");
        findings = findings == null ? List.of() : List.copyOf(findings);
        views = views == null ? List.of() : List.copyOf(views);
    }

    /**
     * Creates the entry without the output of the run.
     *
     * @param model    the model with its configuration
     * @param input    class input of the run
     * @param output   output directory
     * @param findings findings of the run
     * @param views    views of the use cases
     */
    public DocumentedApplication(final BuiltModel model, final AnalysisInput input, final Path output,
            final List<Finding> findings, final List<UseCaseView> views) {
        this(model, input, output, findings, views, null);
    }
}
