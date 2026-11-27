package com.example.shop.client.payment;

import com.example.shop.client.payment.model.PaymentRequest;
import com.example.shop.client.payment.model.PaymentResponse;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

/**
 * API of the payment service, as an API generator would create it for a client.
 */
@Path("/payments")
public interface PaymentApi {

    /**
     * Requests a payment.
     *
     * @param request the request
     * @return the result
     */
    @POST
    PaymentResponse pay(PaymentRequest request);
}
