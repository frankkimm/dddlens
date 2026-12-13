package com.example.payments.adapter.in.messaging;

import io.camunda.client.CamundaClient;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;

/**
 * Receives payments from the bank and passes them to the waiting process.
 */
public class PaymentListener implements MessageListener {

    private static final String RECEIVED = "payment.received";

    private final CamundaClient client;

    /**
     * Creates the listener.
     *
     * @param client the client of the engine
     */
    public PaymentListener(final CamundaClient client) {
        this.client = client;
    }

    @Override
    public void onMessage(final Message message) {
        try {
            client.newPublishMessageCommand().messageName(RECEIVED).correlationKey(message.getStringProperty(
                "orderId")).send().join();
        } catch (final JMSException e) {
            throw new IllegalStateException("the payment cannot be read", e);
        }
    }

    /** Deploys the model and opens the worker of the receipt. */
    public void open() {
        client.newDeployResourceCommand().addResourceFromClasspath("processes/payment.bpmn").send().join();
        client.newWorker().jobType("payment.receipt").handler((jobs, job) -> jobs.newCompleteCommand(job.getKey())
            .send().join()).open();
    }
}
