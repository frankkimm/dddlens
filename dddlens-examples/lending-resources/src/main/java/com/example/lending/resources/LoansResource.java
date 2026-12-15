package com.example.lending.resources;

import com.example.lending.api.LoansApi;
import com.example.lending.application.port.in.LendBookCommand;
import com.example.lending.application.port.in.LendBookUseCase;

/**
 * REST class of the loans, in a package resources and without a path of its own: it takes path and operations from
 * the interface it implements.
 */
public class LoansResource implements LoansApi {

    private final LendBookUseCase lendBook;

    /**
     * Creates the class.
     *
     * @param lendBook lending a book
     */
    public LoansResource(final LendBookUseCase lendBook) {
        this.lendBook = lendBook;
    }

    @Override
    public void lend(final String isbn) {
        lendBook.execute(new LendBookCommand(isbn));
    }
}
