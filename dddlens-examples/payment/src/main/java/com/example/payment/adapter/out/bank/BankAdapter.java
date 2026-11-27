package com.example.payment.adapter.out.bank;

import com.example.payment.application.port.out.BankPort;
import com.example.payment.client.bank.model.Transfer;

/**
 * Access to the bank over its REST interface.
 */
public class BankAdapter implements BankPort {

    private final BankRestClient client;

    /**
     * Creates the adapter.
     *
     * @param client REST client of the bank
     */
    public BankAdapter(final BankRestClient client) {
        this.client = client;
    }

    @Override
    public void transfer(final Transfer transfer) {
        client.transfer(transfer);
    }
}
