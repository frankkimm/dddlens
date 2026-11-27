package com.example.orders.web;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

/**
 * Resource of Jakarta REST without interface.
 */
@Path("/status")
public class StatusResource {

    /**
     * Tells whether the service runs.
     *
     * @return the status
     */
    @GET
    public String status() {
        return "up";
    }
}
