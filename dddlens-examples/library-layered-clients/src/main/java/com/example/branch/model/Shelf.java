package com.example.branch.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Copies of a book on the shelves of the branch.
 */
@Entity
public class Shelf {

    @Id
    private String isbn;

    private int copies;

    /**
     * For the persistence provider.
     */
    protected Shelf() {
    }

    /**
     * Creates the shelf of a book.
     *
     * @param isbn   number of the book
     * @param copies copies in the branch
     */
    public Shelf(final String isbn, final int copies) {
        this.isbn = isbn;
        this.copies = copies;
    }

    /**
     * Adds a copy that arrived from the central library.
     */
    public void receive() {
        copies++;
    }

    /**
     * Copies in the branch.
     *
     * @return the number
     */
    public int copies() {
        return copies;
    }
}
