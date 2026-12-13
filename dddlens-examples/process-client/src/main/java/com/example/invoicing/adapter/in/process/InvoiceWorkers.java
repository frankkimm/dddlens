package com.example.invoicing.adapter.in.process;

import com.example.invoicing.application.steps.InvoiceStep;
import com.example.invoicing.domain.InvoiceFailure;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.worker.JobClient;
import java.util.List;

/**
 * Registers a worker for each step, one for assigning the approval, and deploys the model.
 */
public class InvoiceWorkers {

    /** Job type of the listener that assigns the approval. */
    static final String ASSIGN = "invoice.assign";

    private final CamundaClient client;

    private final List<InvoiceStep> steps;

    /**
     * Creates the registration.
     *
     * @param client the client of the engine
     * @param steps  the steps
     */
    public InvoiceWorkers(final CamundaClient client, final List<InvoiceStep> steps) {
        this.client = client;
        this.steps = steps;
    }

    /** Deploys the model and opens the workers. */
    public void open() {
        client.newDeployResourceCommand().addResourceFromClasspath("processes/invoice.bpmn").send().join();
        for (final InvoiceStep step : steps) {
            client.newWorker().jobType(step.type()).handler((jobs, job) -> {
                final var result = step.perform(job.getVariablesAsMap());
                if (Boolean.FALSE.equals(result.get("booked"))) {
                    fail(jobs, job.getKey(), new InvoiceFailure(InvoiceFailure.DUPLICATE, "booked before"));
                    return;
                }
                if (Boolean.FALSE.equals(result.get("checked"))) {
                    fail(jobs, job.getKey(), new InvoiceFailure(InvoiceFailure.REJECTED, "not correct"));
                    return;
                }
                jobs.newCompleteCommand(job.getKey()).variables(result).send().join();
            }).open();
        }
        client.newWorker().jobType(ASSIGN).handler((jobs, job) -> jobs.newCompleteCommand(job.getKey()).send()
            .join()).open();
    }

    // the code of the error comes from the component of the record
    private static void fail(final JobClient jobs, final long job, final InvoiceFailure failure) {
        jobs.newThrowErrorCommand(job).errorCode(failure.code()).errorMessage(failure.message()).send().join();
    }

    /**
     * Sends an instance back to the check, e.g. after a correction.
     *
     * @param instance key of the instance
     */
    public void checkAgain(final long instance) {
        client.newModifyProcessInstanceCommand(instance).activateElement("Task_check").send().join();
    }

    /**
     * Sends an instance to a review the model does not have.
     *
     * @param instance key of the instance
     */
    public void review(final long instance) {
        client.newModifyProcessInstanceCommand(instance).activateElement("Task_review").send().join();
    }
}
