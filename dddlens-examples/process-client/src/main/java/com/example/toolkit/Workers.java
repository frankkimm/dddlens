package com.example.toolkit;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.worker.JobHandler;

/**
 * A helper of a shared library that opens workers; it lies outside the analysed code of the service.
 */
public final class Workers {

    private Workers() {
    }

    /**
     * Opens a worker for a job type.
     *
     * @param client  the client of the engine
     * @param jobType the job type
     * @param handler what the worker does
     */
    public static void open(final CamundaClient client, final String jobType, final JobHandler handler) {
        client.newWorker().jobType(jobType).handler(handler).open();
    }
}
