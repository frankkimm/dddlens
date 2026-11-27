package com.example.shop.adapter.out.payment;

import com.example.shop.client.payment.PaymentApi;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of the payment service.
 */
@RegisterRestClient(configKey = "payment")
public interface PaymentRestClient extends PaymentApi {
}
