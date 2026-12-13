package de.kimmlingen.dddlens.worker.adapter.in.process;

import de.kimmlingen.dddlens.worker.application.steps.DocumentationStep;
import de.kimmlingen.dddlens.worker.domain.AnalysisFailure;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import io.camunda.client.api.worker.JobWorker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Deploys the process models of dddlens and opens one worker per step: the worker hands the variables of a job to
 * its step and completes the job with what the step returns. An analysis that does not finish ends in the error the
 * model catches at its boundary.
 */
public class DocumentationWorkers implements AutoCloseable {

    /** The process that brings the architecture documentation up to date. */
    static final String MAIN_MODEL = "bpmn/architekturdokumentation-aktualisieren.bpmn";

    /** The process it calls to fetch the sub-charts. */
    static final String CHARTS_MODEL = "bpmn/unter-charts-nachladen.bpmn";

    private final CamundaClient client;

    private final List<DocumentationStep> steps;

    private final List<JobWorker> workers = new ArrayList<>();

    /**
     * Creates the registration.
     *
     * @param client the client of the engine
     * @param steps  the steps
     */
    public DocumentationWorkers(final CamundaClient client, final List<DocumentationStep> steps) {
        this.client = Objects.requireNonNull(client, "client");
        this.steps = List.copyOf(steps);
    }

    /**
     * Deploys the models and opens the workers.
     */
    public void open() {
        client.newDeployResourceCommand().addResourceFromClasspath(MAIN_MODEL)
            .addResourceFromClasspath(CHARTS_MODEL).send().join();
        for (final DocumentationStep step : steps) {
            workers.add(client.newWorker().jobType(step.type()).handler((jobs, job) -> perform(step, jobs, job))
                .open());
        }
    }

    private static void perform(final DocumentationStep step, final JobClient jobs, final ActivatedJob job) {
        final Map<String, Object> variables = job.getVariablesAsMap();
        final Map<String, Object> result = step.perform(variables);
        if (Boolean.FALSE.equals(result.get("analysiert"))) {
            fail(jobs, job.getKey(), AnalysisFailure.of(String.valueOf(variables.get("anwendung")), String.valueOf(
                result.get("status"))));
            return;
        }
        jobs.newCompleteCommand(job.getKey()).variables(result).send().join();
    }

    // the code of the error comes from the component of the record
    private static void fail(final JobClient jobs, final long job, final AnalysisFailure failure) {
        jobs.newThrowErrorCommand(job).errorCode(failure.code()).errorMessage(failure.message()).send().join();
    }

    @Override
    public void close() {
        workers.forEach(JobWorker::close);
        workers.clear();
    }
}
