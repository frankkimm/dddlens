package com.example.lending.adapter.out;

import com.example.lending.application.model.Loan;
import com.example.lending.application.port.out.LoanPort;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the loans in memory.
 */
public class LoanStore implements LoanPort {

    private final List<Loan> loans = new ArrayList<>();

    @Override
    public void save(final Loan loan) {
        loans.add(loan);
    }
}
