package com.example.lending.api;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * The interface of the loans as the build generates it from its description: path and operations are declared here,
 * the implementing class repeats none of them.
 */
@Path("/loans")
public interface LoansApi {

    /**
     * Lends a book.
     *
     * @param isbn the book
     */
    @POST
    void lend(String isbn);
}
