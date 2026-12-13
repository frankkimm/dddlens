package io.camunda.client;

import io.camunda.client.api.Command;

/**
 * Stand-in for the client of the engine, for tests.
 */
public interface CamundaClient {

    /**
     * Starts the registration of a worker.
     *
     * @return the command
     */
    Command newWorker();

    /**
     * Starts the publication of a message.
     *
     * @return the command
     */
    Command newPublishMessageCommand();

    /**
     * Starts a deployment.
     *
     * @return the command
     */
    Command newDeployResourceCommand();

    /**
     * Starts the creation of an instance.
     *
     * @return the command
     */
    Command newCreateInstanceCommand();

    /**
     * Starts throwing an error.
     *
     * @param job key of the job
     * @return the command
     */
    Command newThrowErrorCommand(long job);
}
