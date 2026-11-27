package com.example.library.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import java.util.ArrayList;
import java.util.List;

/**
 * A book of the catalogue with its copies.
 */
@Entity
public class Book {

    @Id
    private String isbn;

    private String title;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Copy> copies = new ArrayList<>();

    /**
     * For the persistence provider.
     */
    protected Book() {
    }

    /**
     * Creates a book without copies.
     *
     * @param isbn  number of the book
     * @param title title
     */
    public Book(final String isbn, final String title) {
        this.isbn = isbn;
        this.title = title;
    }

    /**
     * Adds a copy.
     *
     * @param copy the copy
     */
    public void add(final Copy copy) {
        copies.add(copy);
    }

    /**
     * Number of the book.
     *
     * @return the ISBN
     */
    public String isbn() {
        return isbn;
    }

    /**
     * Title of the book.
     *
     * @return the title
     */
    public String title() {
        return title;
    }
}
