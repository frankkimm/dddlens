package com.example.order.domain;

import io.domainlifecycles.domain.types.ValueObject;
import java.math.BigDecimal;

/**
 * Amount of money in a currency.
 *
 * @param amount   the amount
 * @param currency ISO currency code
 */
public record Money(BigDecimal amount, String currency) implements ValueObject {

    /**
     * Adds another amount of the same currency.
     *
     * @param other the other amount
     * @return the sum
     */
    public Money plus(final Money other) {
        return new Money(amount.add(other.amount), currency);
    }
}
