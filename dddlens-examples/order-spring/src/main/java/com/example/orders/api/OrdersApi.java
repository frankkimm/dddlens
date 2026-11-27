package com.example.orders.api;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * Interface of the orders as a generator writes it from an API description.
 */
@Path("/v1/orders")
public interface OrdersApi {

    /**
     * Returns the amount of an order.
     *
     * @param id identity
     * @return the amount
     */
    @GET
    @Path("/{id}")
    long amount(@PathParam("id") long id);
}
