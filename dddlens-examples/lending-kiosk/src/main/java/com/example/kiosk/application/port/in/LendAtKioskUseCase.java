package com.example.kiosk.application.port.in;

/**
 * Lends a book at the kiosk.
 */
public interface LendAtKioskUseCase {

    /**
     * Lends the book.
     *
     * @param isbn the book
     */
    void execute(String isbn);
}
