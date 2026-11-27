package com.example.shop.client.payment;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * Interface of the payment system, generated from its specification.
 */
@Path("/payments")
public interface PaymentApi {

    /**
     * Requests a payment.
     *
     * @param invoice identity of the invoice
     */
    @POST
    void pay(String invoice);
}
