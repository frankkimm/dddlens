package com.example.lending.application.model;

/**
 * A book lent to a reader.
 */
public class Loan {

    private final LoanId id;

    private final String isbn;

    /**
     * Creates the loan.
     *
     * @param id   its identity
     * @param isbn the book
     */
    public Loan(final LoanId id, final String isbn) {
        this.id = id;
        this.isbn = isbn;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public LoanId id() {
        return id;
    }

    /**
     * Returns the book.
     *
     * @return its ISBN
     */
    public String isbn() {
        return isbn;
    }
}
