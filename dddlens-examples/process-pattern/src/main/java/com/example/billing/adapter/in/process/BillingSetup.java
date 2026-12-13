package com.example.billing.adapter.in.process;

import com.example.billing.application.tasks.BillingTask;
import io.camunda.client.CamundaClient;
import java.util.List;
import java.util.Properties;

/**
 * Registers the tasks and the shortcuts under the job types of the configuration and deploys the models it names.
 */
public class BillingSetup {

    private final CamundaClient client;

    private final Properties settings;

    /**
     * Creates the setup.
     *
     * @param client   the client of the engine
     * @param settings the configuration
     */
    public BillingSetup(final CamundaClient client, final Properties settings) {
        this.client = client;
        this.settings = settings;
    }

    /**
     * Registers every task and every shortcut.
     *
     * @param tasks the tasks
     */
    public void open(final List<BillingTask> tasks) {
        for (final BillingTask task : tasks) {
            final String type = settings.getProperty("billing.tasks." + task.name() + ".type");
            client.newWorker().jobType(type).handler((jobs, job) -> task.run(job.getVariable("billId").toString()))
                .open();
        }
        for (final String key : settings.stringPropertyNames()) {
            if (key.startsWith("billing.shortcuts.")) {
                client.newWorker().jobType(settings.getProperty(key)).handler((jobs, job) -> { }).open();
            }
            if (key.startsWith("billing.models.")) {
                client.newDeployResourceCommand().addResourceFromClasspath(settings.getProperty(key)).send().join();
            }
        }
    }
}
