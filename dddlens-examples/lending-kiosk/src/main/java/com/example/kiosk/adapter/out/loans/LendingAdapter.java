package com.example.kiosk.adapter.out.loans;

import com.example.kiosk.application.port.out.LendingPort;

/**
 * Lends books through the REST client.
 */
public class LendingAdapter implements LendingPort {

    private final LoansClient client;

    /**
     * Creates the adapter.
     *
     * @param client the client
     */
    public LendingAdapter(final LoansClient client) {
        this.client = client;
    }

    @Override
    public void lend(final String isbn) {
        client.lend(isbn);
    }
}
