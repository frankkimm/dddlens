package com.example.billing.web;

import com.example.billing.application.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Payments for programs.
 */
@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService payments;

    /**
     * Creates the controller.
     *
     * @param payments the service taking payments
     */
    public PaymentController(final PaymentService payments) {
        this.payments = payments;
    }

    /**
     * Requests a payment.
     *
     * @param amount amount in cent
     * @return identity of the payment
     */
    @PostMapping
    public String pay(final long amount) {
        return payments.pay(amount);
    }

    /**
     * Reads the state of a payment.
     *
     * @param id identity of the payment
     * @return the state
     */
    @GetMapping("/{id}")
    public String state(@PathVariable final String id) {
        return "open";
    }
}
