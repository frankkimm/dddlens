package com.example.stock.service;

import com.example.stock.model.StockItem;
import java.util.HashMap;
import java.util.Map;

/**
 * Keeps the stock: tells how many copies are left and reserves them.
 */
public class StockService {

    private final Map<String, StockItem> items = new HashMap<>();

    /**
     * Copies of a book on the shelves.
     *
     * @param isbn number of the book
     * @return the number; 0 for unknown books
     */
    public int available(final String isbn) {
        final StockItem item = items.get(isbn);
        return item == null ? 0 : item.available();
    }

    /**
     * Reserves a copy of a book.
     *
     * @param isbn number of the book
     */
    public void reserve(final String isbn) {
        items.computeIfAbsent(isbn, key -> new StockItem(key, 0)).reserve();
    }
}
