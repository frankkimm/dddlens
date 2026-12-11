package com.example.events.artemis.domain;

/**
 * Quantity of an article in stock.
 *
 * @param article  the article
 * @param quantity the quantity
 */
public record StockLevel(String article, int quantity) {
}
