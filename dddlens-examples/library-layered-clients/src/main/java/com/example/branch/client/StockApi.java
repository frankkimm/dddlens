package com.example.branch.client;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * Interface of the stock of the central library, as a generator writes it from the description of the stock.
 */
@Path("/stock")
public interface StockApi {

    /**
     * Copies of a book on the shelves of the central library.
     *
     * @param isbn number of the book
     * @return the number
     */
    @GET
    @Path("/{isbn}")
    int available(@PathParam("isbn") String isbn);
}
