package com.example.payment.api.rest;

import com.example.payment.api.rest.model.PaymentOrder;
import com.example.payment.api.rest.model.PaymentReceipt;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * REST interface of the payments, as an API generator would create it.
 */
@Path("/payments")
public interface PaymentApi {

    /**
     * Pays an order.
     *
     * @param request the request
     * @return the receipt
     */
    @POST
    PaymentReceipt pay(PaymentOrder request);
}
