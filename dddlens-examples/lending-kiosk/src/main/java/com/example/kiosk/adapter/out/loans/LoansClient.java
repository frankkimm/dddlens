package com.example.kiosk.adapter.out.loans;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of the loans of the lending service.
 */
@RegisterRestClient(configKey = "lending")
@Path("/loans")
public interface LoansClient {

    /**
     * Lends a book.
     *
     * @param isbn the book
     */
    @POST
    void lend(String isbn);
}
