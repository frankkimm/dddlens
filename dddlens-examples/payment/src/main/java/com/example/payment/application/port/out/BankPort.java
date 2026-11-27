package com.example.payment.application.port.out;

import com.example.payment.client.bank.model.Transfer;

/**
 * Access to the bank. The port takes the transfer model of the bank as it is.
 */
public interface BankPort {

    /**
     * Transfers money.
     *
     * @param transfer the transfer in the model of the bank
     */
    void transfer(Transfer transfer);
}
