package com.example.library.web;

/**
 * A copy of a book as the REST interface receives it.
 *
 * @param isbn  number of the book
 * @param copy  number of the copy
 * @param shelf shelf of the copy
 */
public record BookDto(String isbn, Long copy, String shelf) {
}
