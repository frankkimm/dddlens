package com.example.library.lending.application;

import com.example.library.lending.domain.PatronId;
import com.example.library.lending.domain.Patrons;

/**
 * Use case: a patron places a book on hold.
 */
public class PlacingOnHold {

    private final Patrons patrons;

    /**
     * Creates the use case.
     *
     * @param patrons the repository
     */
    public PlacingOnHold(final Patrons patrons) {
        this.patrons = patrons;
    }

    /**
     * Places a book on hold.
     *
     * @param patron identity of the patron
     * @param book   identity of the book
     */
    public void placeOnHold(final PatronId patron, final String book) {
        patrons.find(patron).ifPresent(found -> {
            found.placeOnHold(book);
            patrons.save(found);
        });
    }
}
