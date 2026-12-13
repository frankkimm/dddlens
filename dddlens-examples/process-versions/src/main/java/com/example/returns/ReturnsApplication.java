package com.example.returns;

import io.camunda.client.annotation.Deployment;

/**
 * Starts the service and deploys its model.
 */
@Deployment(resources = "classpath:/processes/returns.bpmn")
public class ReturnsApplication {
}
