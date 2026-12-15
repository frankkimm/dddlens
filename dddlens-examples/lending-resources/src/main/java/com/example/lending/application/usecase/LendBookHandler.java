package com.example.lending.application.usecase;

import com.example.lending.application.model.Loan;
import com.example.lending.application.model.LoanId;
import com.example.lending.application.port.in.LendBookCommand;
import com.example.lending.application.port.in.LendBookUseCase;
import com.example.lending.application.port.out.LoanPort;

/**
 * Lends a book and keeps the loan.
 */
public class LendBookHandler implements LendBookUseCase {

    private final LoanPort loans;

    private long next;

    /**
     * Creates the handler.
     *
     * @param loans the loans
     */
    public LendBookHandler(final LoanPort loans) {
        this.loans = loans;
    }

    @Override
    public void execute(final LendBookCommand command) {
        loans.save(new Loan(new LoanId(++next), command.isbn()));
    }
}
