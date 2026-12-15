package com.example.ledger.web;

import com.example.ledger.service.BookingService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import java.util.List;

/**
 * REST interface of the ledger.
 */
@Path("/bookings")
public class BookingsController {

    private final BookingService bookings;

    /**
     * Creates the controller.
     *
     * @param bookings the bookings
     */
    public BookingsController(final BookingService bookings) {
        this.bookings = bookings;
    }

    /**
     * Books an amount under the identifier of an invoice.
     *
     * @param id     the identifier of the invoice
     * @param amount the amount
     */
    @PUT
    @Path("/{id}")
    public void book(@PathParam("id") final String id, final long amount) {
        bookings.book(id, amount);
    }

    /**
     * The identifiers of all bookings; no specification describes this endpoint.
     *
     * @return the identifiers
     */
    @GET
    public List<String> list() {
        return bookings.identifiers();
    }
}
