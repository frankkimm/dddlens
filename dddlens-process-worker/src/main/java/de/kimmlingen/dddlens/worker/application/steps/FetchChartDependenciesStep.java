package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Lets the web UI render the charts of every application in one environment, which fetches the sub-charts they
 * depend on, so that the analysis sees complete trees of resources.
 */
public class FetchChartDependenciesStep implements DocumentationStep {

    /** Environment whose charts are rendered when the instance names none. */
    static final String DEFAULT_ENVIRONMENT = "default";

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public FetchChartDependenciesStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "charts.dependencies";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final String environment = DocumentationStep.text(variables, "umgebung", DEFAULT_ENVIRONMENT);
        int resources = 0;
        for (final Object application : applications(variables)) {
            resources += dddlens.deploymentResources(environment, application.toString());
        }
        return Map.of("ressourcen", resources);
    }

    private static List<?> applications(final Map<String, Object> variables) {
        return variables.get("anwendungen") instanceof final List<?> list ? list : List.of();
    }
}
