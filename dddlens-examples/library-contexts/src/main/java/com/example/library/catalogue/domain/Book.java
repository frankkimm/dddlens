package com.example.library.catalogue.domain;

/**
 * Book of the catalogue.
 */
public class Book {

    private final Isbn isbn;

    private String title;

    /**
     * Creates a book.
     *
     * @param isbn  number
     * @param title title
     */
    public Book(final Isbn isbn, final String title) {
        this.isbn = isbn;
        this.title = title;
    }

    /**
     * Changes the title.
     *
     * @param newTitle the title
     */
    public void retitle(final String newTitle) {
        title = newTitle;
    }

    /**
     * Number.
     *
     * @return the number
     */
    public Isbn isbn() {
        return isbn;
    }
}
