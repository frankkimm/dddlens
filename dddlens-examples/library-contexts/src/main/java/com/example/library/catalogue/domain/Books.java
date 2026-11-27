package com.example.library.catalogue.domain;

import java.util.Optional;

/**
 * Repository of the books.
 */
public interface Books {

    /**
     * Finds a book.
     *
     * @param isbn number
     * @return the book
     */
    Optional<Book> find(Isbn isbn);

    /**
     * Saves a book.
     *
     * @param book the book
     */
    void save(Book book);
}
