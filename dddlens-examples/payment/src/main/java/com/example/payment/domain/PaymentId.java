package com.example.payment.domain;

import java.util.UUID;

/**
 * Identity of a payment.
 *
 * @param value identity value
 */
public record PaymentId(UUID value) {
}
