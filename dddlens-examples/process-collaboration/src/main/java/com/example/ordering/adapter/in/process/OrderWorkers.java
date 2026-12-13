package com.example.ordering.adapter.in.process;

import io.camunda.client.CamundaClient;
import java.util.Map;

/**
 * Deploys the model, performs its steps and tells the process about cancellations.
 */
public class OrderWorkers {

    private final CamundaClient client;

    /**
     * Creates the workers.
     *
     * @param client the client of the engine
     */
    public OrderWorkers(final CamundaClient client) {
        this.client = client;
    }

    /** Deploys the model and opens the workers. */
    public void open() {
        client.newDeployResourceCommand().addResourceFromClasspath("processes/ordering.bpmn").send().join();
        client.newWorker().jobType("order.confirm").handler((jobs, job) -> jobs.newCompleteCommand(job.getKey())
            .variables(Map.of("confirmed", true)).send().join()).open();
        client.newWorker().jobType("order.remind").handler((jobs, job) -> jobs.newCompleteCommand(job.getKey())
            .send().join()).open();
    }

    /**
     * Tells the process of an order that the customer cancelled it.
     *
     * @param orderId the order
     */
    public void cancelled(final String orderId) {
        client.newPublishMessageCommand().messageName("order.cancelled").correlationKey(orderId).send().join();
    }

    /**
     * Starts the process of an order.
     *
     * @param orderId the order
     */
    public void start(final String orderId) {
        client.newCreateInstanceCommand().bpmnProcessId("ordering").latestVersion()
            .variables(Map.of("orderId", orderId)).send().join();
    }
}
