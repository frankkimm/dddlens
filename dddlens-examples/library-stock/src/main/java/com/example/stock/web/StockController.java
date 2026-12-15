package com.example.stock.web;

import com.example.stock.service.StockService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * REST interface of the stock.
 */
@Path("/stock")
public class StockController {

    private final StockService stock;

    /**
     * Creates the controller.
     *
     * @param stock the stock
     */
    public StockController(final StockService stock) {
        this.stock = stock;
    }

    /**
     * Copies of a book on the shelves.
     *
     * @param isbn number of the book
     * @return the number
     */
    @GET
    @Path("/{isbn}")
    public int available(@PathParam("isbn") final String isbn) {
        return stock.available(isbn);
    }

    /**
     * Reserves a copy of a book.
     *
     * @param isbn number of the book
     */
    @POST
    @Path("/{isbn}/reservations")
    public void reserve(@PathParam("isbn") final String isbn) {
        stock.reserve(isbn);
    }
}
