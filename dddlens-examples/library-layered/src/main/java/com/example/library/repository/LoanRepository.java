package com.example.library.repository;

import com.example.library.model.Loan;
import com.example.library.model.LoanId;
import java.util.List;

/**
 * Stores the loans.
 */
public interface LoanRepository {

    /**
     * Loans of a member.
     *
     * @param member number of the member
     * @return the loans
     */
    List<Loan> findByMember(String member);

    /**
     * Stores a loan.
     *
     * @param loan the loan
     */
    void save(Loan loan);

    /**
     * Removes a returned loan.
     *
     * @param id the loan
     */
    void delete(LoanId id);
}
