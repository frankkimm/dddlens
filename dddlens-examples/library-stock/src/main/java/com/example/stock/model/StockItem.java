package com.example.stock.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Copies of a book in the stock of the central library.
 */
@Entity
public class StockItem {

    @Id
    private String isbn;

    private int available;

    /**
     * For the persistence provider.
     */
    protected StockItem() {
    }

    /**
     * Creates the stock of a book.
     *
     * @param isbn      number of the book
     * @param available copies on the shelves
     */
    public StockItem(final String isbn, final int available) {
        this.isbn = isbn;
        this.available = available;
    }

    /**
     * Reserves a copy for a branch.
     */
    public void reserve() {
        if (available == 0) {
            throw new IllegalStateException("no copy of " + isbn + " left");
        }
        available--;
    }

    /**
     * Copies on the shelves.
     *
     * @return the number
     */
    public int available() {
        return available;
    }
}
