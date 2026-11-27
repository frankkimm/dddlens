package com.example.library.repository;

import com.example.library.model.Book;
import java.util.Optional;

/**
 * Stores the books.
 */
public interface BookRepository {

    /**
     * Finds a book.
     *
     * @param isbn number of the book
     * @return the book, empty if unknown
     */
    Optional<Book> findById(String isbn);

    /**
     * Stores a book with its copies.
     *
     * @param book the book
     */
    void save(Book book);
}
