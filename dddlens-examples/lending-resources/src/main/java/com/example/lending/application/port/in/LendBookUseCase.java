package com.example.lending.application.port.in;

/**
 * Lends a book to a reader.
 */
public interface LendBookUseCase {

    /**
     * Lends the book.
     *
     * @param command what to lend
     */
    void execute(LendBookCommand command);
}
