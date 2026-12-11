package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ReportPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Renders the assignment report as Markdown in the language of the output.
 */
public class ReportAdapter implements ReportPort {

    private final Supplier<List<ExtensionInfo>> extensions;

    /**
     * Creates the adapter without extensions in the report.
     */
    public ReportAdapter() {
        this(List::of);
    }

    /**
     * Creates the adapter that names the extensions of the run that differ from the shipped ones.
     *
     * @param extensions the extensions of the run, asked for when a report is written
     */
    public ReportAdapter(final Supplier<List<ExtensionInfo>> extensions) {
        this.extensions = extensions;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document report(final ArchitectureModel model, final RenderingEnvironment environment) {
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final Labels labels = Labels.of(output.language());
        final List<String> sections = new ArrayList<>(BasisSection.lines(environment.input().basis(), labels));
        final List<String> conventions = ConventionSection.lines(environment.configuration().conventions().report(),
            labels);
        if (!conventions.isEmpty() && !sections.isEmpty()) {
            sections.add("");
        }
        sections.addAll(conventions);
        final List<String> plugins = ExtensionSection.lines(extensions.get(), labels);
        if (!plugins.isEmpty() && !sections.isEmpty()) {
            sections.add("");
        }
        sections.addAll(plugins);
        final String report = AssignmentReportWriter.render(model, labels, environment.useCaseViews(),
            environment.handovers(model).paths());
        return new Document(DiagramNaming.of(output).reportFile(),
            sections.isEmpty() ? report : report + "\n\n" + String.join("\n", sections));
    }
}
