package com.example.ledger.service;

import com.example.ledger.model.Booking;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the bookings: books each invoice once.
 */
public class BookingService {

    private final Map<String, Booking> bookings = new LinkedHashMap<>();

    /**
     * Books an amount under the identifier of an invoice.
     *
     * @param id     the identifier of the invoice
     * @param amount the amount
     */
    public void book(final String id, final long amount) {
        if (bookings.putIfAbsent(id, new Booking(id, amount)) != null) {
            throw new IllegalStateException(id + " was booked before");
        }
    }

    /**
     * The identifiers of all bookings.
     *
     * @return the identifiers in the order of booking
     */
    public List<String> identifiers() {
        return new ArrayList<>(bookings.keySet());
    }
}
