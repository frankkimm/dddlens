package com.example.orderimport.adapter.in;

import com.example.orderimport.application.model.ImportResult;
import com.example.orderimport.application.port.in.ImportOrdersCommand;
import com.example.orderimport.application.port.in.ImportOrdersUseCase;
import java.util.List;

/**
 * Entry point for imports (e.g. a REST resource).
 */
public class OrderImportResource {

    private final ImportOrdersUseCase importOrders;

    /**
     * Creates the resource.
     *
     * @param importOrders the use case
     */
    public OrderImportResource(final ImportOrdersUseCase importOrders) {
        this.importOrders = importOrders;
    }

    /**
     * Starts an import.
     *
     * @param source       name of the source
     * @param orderNumbers order numbers
     * @return the result
     */
    public ImportResult start(final String source, final List<String> orderNumbers) {
        return importOrders.execute(new ImportOrdersCommand(source, orderNumbers));
    }
}
