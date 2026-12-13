package com.example.shipping;

import io.camunda.client.annotation.Deployment;

/**
 * Starts the service and deploys every model among its resources.
 */
@Deployment(resources = "classpath*:/processes/*.bpmn")
public class ShippingApplication {
}
