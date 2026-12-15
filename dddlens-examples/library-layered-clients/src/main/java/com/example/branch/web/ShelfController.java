package com.example.branch.web;

import com.example.branch.service.ShelfService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * REST interface of the branch.
 */
@Path("/shelves")
public class ShelfController {

    private final ShelfService shelves;

    /**
     * Creates the controller.
     *
     * @param shelves the shelves
     */
    public ShelfController(final ShelfService shelves) {
        this.shelves = shelves;
    }

    /**
     * Copies of a book.
     *
     * @param isbn number of the book
     * @return the number
     */
    @GET
    @Path("/{isbn}")
    public int available(@PathParam("isbn") final String isbn) {
        return shelves.available(isbn);
    }

    /**
     * Reviews of a book.
     *
     * @param isbn number of the book
     * @return the reviews
     */
    @GET
    @Path("/{isbn}/reviews")
    public String reviews(@PathParam("isbn") final String isbn) {
        return shelves.reviews(isbn);
    }

    /**
     * Orders a copy from the central library.
     *
     * @param isbn number of the book
     */
    @POST
    @Path("/{isbn}/orders")
    public void order(@PathParam("isbn") final String isbn) {
        shelves.order(isbn);
    }
}
