package com.example.orders.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Declared client of the billing service; its address comes from the configuration at run time.
 */
@FeignClient(name = "billing")
public interface PaymentClient {

    /**
     * Requests a payment.
     *
     * @param amount amount in cent
     * @return identity of the payment
     */
    @PostMapping("/payments")
    String pay(long amount);

    /**
     * Reads the state of a payment.
     *
     * @param id identity of the payment
     * @return the state
     */
    @GetMapping("/payments/{id}")
    String state(@PathVariable("id") String id);
}
