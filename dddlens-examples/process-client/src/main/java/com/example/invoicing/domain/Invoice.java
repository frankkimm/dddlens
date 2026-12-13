package com.example.invoicing.domain;

/**
 * An invoice to check and book.
 *
 * @param id     identifier
 * @param amount amount in cent
 */
public record Invoice(String id, long amount) {
}
