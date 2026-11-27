package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.port.out.ReportPort;
import de.kimmlingen.dddlens.application.service.DiagramNaming;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;

/**
 * Renders the assignment report as Markdown in the language of the output.
 */
public class ReportAdapter implements ReportPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document report(final ArchitectureModel model, final RenderingEnvironment environment) {
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final Labels labels = Labels.of(output.language());
        final List<String> basis = BasisSection.lines(environment.input().basis(), labels);
        final String report = AssignmentReportWriter.render(model, labels, environment.useCaseViews());
        return new Document(DiagramNaming.of(output).reportFile(),
            basis.isEmpty() ? report : report + "\n\n" + String.join("\n", basis));
    }
}
