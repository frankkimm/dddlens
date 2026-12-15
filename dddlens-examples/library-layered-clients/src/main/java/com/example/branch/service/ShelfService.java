package com.example.branch.service;

import com.example.branch.client.ReviewsClient;
import com.example.branch.client.StockClient;
import com.example.branch.model.Shelf;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.client.RestClient;

/**
 * Keeps the shelves of the branch; asks the central library for copies and reserves them there.
 */
public class ShelfService {

    private final Map<String, Shelf> shelves = new HashMap<>();

    private final StockClient stock;

    private final ReviewsClient reviews;

    private final RestClient central;

    /**
     * Creates the service.
     *
     * @param stock   client of the stock of the central library
     * @param reviews client of the reviews
     * @param central HTTP client of the central library
     */
    public ShelfService(final StockClient stock, final ReviewsClient reviews, final RestClient central) {
        this.stock = stock;
        this.reviews = reviews;
        this.central = central;
    }

    /**
     * Copies of a book in the branch and, if there are none, in the central library.
     *
     * @param isbn number of the book
     * @return the number
     */
    public int available(final String isbn) {
        final Shelf shelf = shelves.get(isbn);
        return shelf != null && shelf.copies() > 0 ? shelf.copies() : stock.available(isbn);
    }

    /**
     * Reviews of a book.
     *
     * @param isbn number of the book
     * @return the reviews
     */
    public String reviews(final String isbn) {
        return reviews.reviews(isbn);
    }

    /**
     * Orders a copy from the central library.
     *
     * @param isbn number of the book
     */
    public void order(final String isbn) {
        central.post().uri("/stock/{isbn}/reservations", isbn).retrieve().toBodilessEntity();
        shelves.computeIfAbsent(isbn, key -> new Shelf(key, 0)).receive();
    }
}
