package com.example.library.catalogue.infrastructure;

import com.example.library.catalogue.domain.Book;
import com.example.library.catalogue.domain.Books;
import com.example.library.catalogue.domain.Isbn;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Books kept in memory.
 */
public class InMemoryBooks implements Books {

    private final Map<Isbn, Book> books = new HashMap<>();

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Book> find(final Isbn isbn) {
        return Optional.ofNullable(books.get(isbn));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void save(final Book book) {
        books.put(book.isbn(), book);
    }
}
