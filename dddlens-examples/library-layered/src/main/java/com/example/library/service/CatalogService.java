package com.example.library.service;

import com.example.library.model.Book;
import com.example.library.model.Copy;
import com.example.library.repository.BookRepository;

/**
 * Keeps the catalogue: adds books and copies.
 */
public class CatalogService {

    private final BookRepository books;

    /**
     * Creates the service.
     *
     * @param books the books
     */
    public CatalogService(final BookRepository books) {
        this.books = books;
    }

    /**
     * Adds a copy to a book.
     *
     * @param isbn  number of the book
     * @param copy  number of the copy
     * @param shelf shelf of the copy
     */
    public void addCopy(final String isbn, final Long copy, final String shelf) {
        final Book book = books.findById(isbn).orElseThrow();
        book.add(new Copy(copy, shelf));
        books.save(book);
    }
}
