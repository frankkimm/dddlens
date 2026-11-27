package com.example.library.web;

import com.example.library.service.CatalogService;
import com.example.library.service.LendingService;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * REST interface of the library.
 */
@Path("/books")
public class BookController {

    private final CatalogService catalog;

    private final LendingService lending;

    /**
     * Creates the controller.
     *
     * @param catalog the catalogue
     * @param lending the lending
     */
    public BookController(final CatalogService catalog, final LendingService lending) {
        this.catalog = catalog;
        this.lending = lending;
    }

    /**
     * Adds a copy.
     *
     * @param request the copy
     */
    @POST
    @Path("/copies")
    public void addCopy(final BookDto request) {
        catalog.addCopy(request.isbn(), request.copy(), request.shelf());
    }

    /**
     * Lends a copy.
     *
     * @param request the loan
     */
    @POST
    @Path("/loans")
    public void lend(final LoanRequest request) {
        lending.lend(request.isbn(), request.copy(), request.member());
    }
}
