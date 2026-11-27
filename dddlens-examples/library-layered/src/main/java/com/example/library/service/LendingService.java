package com.example.library.service;

import com.example.library.model.Loan;
import com.example.library.model.LoanId;
import com.example.library.model.Period;
import com.example.library.repository.BookRepository;
import com.example.library.repository.LoanRepository;
import java.time.LocalDate;

/**
 * Lends copies to members and takes them back.
 */
public class LendingService {

    private final LoanRepository loans;

    private final BookRepository books;

    /**
     * Creates the service.
     *
     * @param loans the loans
     * @param books the books
     */
    public LendingService(final LoanRepository loans, final BookRepository books) {
        this.loans = loans;
        this.books = books;
    }

    /**
     * Lends a copy for four weeks.
     *
     * @param isbn   number of the book
     * @param copy   number of the copy
     * @param member number of the member
     */
    public void lend(final String isbn, final Long copy, final String member) {
        books.findById(isbn).orElseThrow();
        final LocalDate today = LocalDate.now();
        loans.save(new Loan(new LoanId(member, copy), new Period(today, today.plusWeeks(4))));
    }

    /**
     * Takes a copy back.
     *
     * @param member number of the member
     * @param copy   number of the copy
     */
    public void giveBack(final String member, final Long copy) {
        loans.delete(new LoanId(member, copy));
    }
}
