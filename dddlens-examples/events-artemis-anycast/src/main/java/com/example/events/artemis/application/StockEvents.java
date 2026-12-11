package com.example.events.artemis.application;

import com.example.events.artemis.domain.StockLevel;

/**
 * Announces changes of the stock.
 */
public interface StockEvents {

    /**
     * Announces a new level.
     *
     * @param level the level
     */
    void changed(StockLevel level);
}
