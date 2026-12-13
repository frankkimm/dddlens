package com.example.invoicing.adapter.in.process;

import com.example.toolkit.Workers;
import io.camunda.client.CamundaClient;

/**
 * Opens the worker that archives a booked invoice, through the helper of the shared library, and one whose job type
 * comes from the environment.
 */
public class ArchiveWorkers {

    private final CamundaClient client;

    /**
     * Creates the registration.
     *
     * @param client the client of the engine
     */
    public ArchiveWorkers(final CamundaClient client) {
        this.client = client;
    }

    /** Opens the workers. */
    public void open() {
        Workers.open(client, "invoice.archive", (jobs, job) -> jobs.newCompleteCommand(job.getKey()).send().join());
        Workers.open(client, System.getenv("AUDIT_JOB_TYPE"), (jobs, job) -> jobs.newCompleteCommand(job.getKey())
            .send().join());
    }
}
