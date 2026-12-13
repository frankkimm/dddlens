package com.example.invoicing.adapter.out.ledger;

import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of the ledger, a partner system outside the workspace.
 */
@RegisterRestClient(configKey = "ledger")
@Path("/bookings")
public interface LedgerClient {

    /**
     * Books an amount under the identifier of an invoice.
     *
     * @param id     the identifier of the invoice
     * @param amount the amount
     * @return the answer; 409 if it was booked before
     */
    @PUT
    @Path("/{id}")
    Response book(@PathParam("id") String id, long amount);
}
