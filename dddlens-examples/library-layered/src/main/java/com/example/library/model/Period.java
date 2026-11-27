package com.example.library.model;

import jakarta.persistence.Embeddable;
import java.time.LocalDate;

/**
 * Period of a loan.
 */
@Embeddable
public class Period {

    private LocalDate start;

    private LocalDate end;

    /**
     * For the persistence provider.
     */
    protected Period() {
    }

    /**
     * Creates a period.
     *
     * @param start first day
     * @param end   last day
     */
    public Period(final LocalDate start, final LocalDate end) {
        this.start = start;
        this.end = end;
    }

    /**
     * Last day of the period.
     *
     * @return the last day
     */
    public LocalDate end() {
        return end;
    }
}
