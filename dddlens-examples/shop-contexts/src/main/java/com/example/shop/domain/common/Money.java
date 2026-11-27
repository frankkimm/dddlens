package com.example.shop.domain.common;

import java.math.BigDecimal;

/**
 * Amount of money, shared by all parts of the shop.
 *
 * @param amount   the amount
 * @param currency ISO currency code
 */
public record Money(BigDecimal amount, String currency) {
}
