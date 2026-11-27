package com.example.library.lending.domain;

import com.example.library.commons.Version;
import java.util.ArrayList;
import java.util.List;

/**
 * Patron who places books on hold.
 */
public class Patron {

    private final PatronId id;

    private final List<String> holds = new ArrayList<>();

    private Version version = new Version(0);

    /**
     * Creates a patron.
     *
     * @param id identity
     */
    public Patron(final PatronId id) {
        this.id = id;
    }

    /**
     * Places a book on hold.
     *
     * @param book identity of the book
     */
    public void placeOnHold(final String book) {
        holds.add(book);
        version = new Version(version.value() + 1);
    }

    /**
     * Identity.
     *
     * @return the identity
     */
    public PatronId id() {
        return id;
    }
}
