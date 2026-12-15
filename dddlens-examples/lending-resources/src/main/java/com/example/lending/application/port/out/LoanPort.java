package com.example.lending.application.port.out;

import com.example.lending.application.model.Loan;

/**
 * Keeps the loans.
 */
public interface LoanPort {

    /**
     * Saves a loan.
     *
     * @param loan the loan
     */
    void save(Loan loan);
}
