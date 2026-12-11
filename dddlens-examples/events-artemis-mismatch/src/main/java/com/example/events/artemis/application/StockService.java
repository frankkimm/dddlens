package com.example.events.artemis.application;

import com.example.events.artemis.domain.StockLevel;

/**
 * Books goods in and out.
 */
public class StockService {

    private final StockEvents events;

    /**
     * Creates the service.
     *
     * @param events where changes are announced
     */
    public StockService(final StockEvents events) {
        this.events = events;
    }

    /**
     * Books a quantity of an article.
     *
     * @param article  the article
     * @param quantity the new quantity
     */
    public void book(final String article, final int quantity) {
        events.changed(new StockLevel(article, quantity));
    }
}
