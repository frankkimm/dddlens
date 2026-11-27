package com.example.orderimport.application.port.in;

import com.example.orderimport.application.model.ImportResult;

/**
 * Imports orders.
 */
public interface ImportOrdersUseCase {

    /**
     * Imports the orders.
     *
     * @param command the command
     * @return the result
     */
    ImportResult execute(ImportOrdersCommand command);
}
