package com.example.library.lending.domain;

import java.util.Optional;

/**
 * Repository of the patrons.
 */
public interface Patrons {

    /**
     * Finds a patron.
     *
     * @param id identity
     * @return the patron
     */
    Optional<Patron> find(PatronId id);

    /**
     * Saves a patron.
     *
     * @param patron the patron
     */
    void save(Patron patron);
}
