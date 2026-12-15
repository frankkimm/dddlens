package com.example.lending.application.port.in;

/**
 * Lends a book.
 *
 * @param isbn the book
 */
public record LendBookCommand(String isbn) {
}
