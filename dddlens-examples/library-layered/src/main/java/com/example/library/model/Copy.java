package com.example.library.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * A copy of a book on the shelf; it belongs to its book.
 */
@Entity
public class Copy {

    @Id
    private Long id;

    private String shelf;

    /**
     * For the persistence provider.
     */
    protected Copy() {
    }

    /**
     * Creates a copy.
     *
     * @param id    number of the copy
     * @param shelf shelf it stands on
     */
    public Copy(final Long id, final String shelf) {
        this.id = id;
        this.shelf = shelf;
    }

    /**
     * Shelf of the copy.
     *
     * @return the shelf
     */
    public String shelf() {
        return shelf;
    }
}
