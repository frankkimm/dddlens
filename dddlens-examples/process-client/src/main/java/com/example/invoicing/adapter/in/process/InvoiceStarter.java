package com.example.invoicing.adapter.in.process;

import com.example.invoicing.application.port.in.StartInvoicingUseCase;
import io.camunda.client.CamundaClient;
import java.util.Map;

/**
 * Starts the invoicing process.
 */
public class InvoiceStarter implements StartInvoicingUseCase {

    private final CamundaClient client;

    /**
     * Creates the starter.
     *
     * @param client the client of the engine
     */
    public InvoiceStarter(final CamundaClient client) {
        this.client = client;
    }

    @Override
    public void start(final String invoiceId, final long amount) {
        client.newCreateInstanceCommand().bpmnProcessId("invoicing").latestVersion()
            .variables(Map.of("invoiceId", invoiceId, "amount", amount)).send().join();
    }
}
