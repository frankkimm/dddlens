package com.example.branch.client;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of the stock of the central library; its operations come from the interface it extends.
 */
@RegisterRestClient(configKey = "stock")
public interface StockClient extends StockApi {
}
