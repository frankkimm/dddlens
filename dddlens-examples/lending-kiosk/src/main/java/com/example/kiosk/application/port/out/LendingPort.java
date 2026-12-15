package com.example.kiosk.application.port.out;

/**
 * The lending service.
 */
public interface LendingPort {

    /**
     * Lends a book.
     *
     * @param isbn the book
     */
    void lend(String isbn);
}
