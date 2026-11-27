package com.example.payment.client.bank;

import com.example.payment.client.bank.model.Transfer;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * API of the bank, as an API generator would create it for a client.
 */
@Path("/transfers")
public interface BankApi {

    /**
     * Transfers money.
     *
     * @param transfer the transfer
     */
    @POST
    void transfer(Transfer transfer);
}
