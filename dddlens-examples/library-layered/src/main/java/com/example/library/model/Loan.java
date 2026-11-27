package com.example.library.model;

import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;

/**
 * Loan of a copy to a member for a period.
 */
@Entity
public class Loan {

    @EmbeddedId
    private LoanId id;

    @Embedded
    private Period period;

    /**
     * For the persistence provider.
     */
    protected Loan() {
    }

    /**
     * Creates a loan.
     *
     * @param id     member and copy
     * @param period period of the loan
     */
    public Loan(final LoanId id, final Period period) {
        this.id = id;
        this.period = period;
    }

    /**
     * Member and copy of the loan.
     *
     * @return the identity
     */
    public LoanId id() {
        return id;
    }

    /**
     * Period of the loan.
     *
     * @return the period
     */
    public Period period() {
        return period;
    }
}
