package io.camunda.client.api;

import java.util.Map;

/**
 * Stand-in for the builders of the commands of the client, for tests.
 */
public interface Command {

    /**
     * Sets the job type.
     *
     * @param type the type
     * @return this command
     */
    Command jobType(String type);

    /**
     * Sets the handler.
     *
     * @param handler the handler
     * @return this command
     */
    Command handler(Object handler);

    /**
     * Sets the name of a message.
     *
     * @param name the name
     * @return this command
     */
    Command messageName(String name);

    /**
     * Sets variables.
     *
     * @param variables the variables
     * @return this command
     */
    Command variables(Map<String, Object> variables);

    /**
     * Adds a resource.
     *
     * @param resource the resource
     * @return this command
     */
    Command addResourceFromClasspath(String resource);

    /**
     * Sets the process.
     *
     * @param id the identifier
     * @return this command
     */
    Command bpmnProcessId(String id);

    /**
     * Sets the error code.
     *
     * @param code the code
     * @return this command
     */
    Command errorCode(String code);

    /**
     * Sends the command.
     */
    void send();
}
