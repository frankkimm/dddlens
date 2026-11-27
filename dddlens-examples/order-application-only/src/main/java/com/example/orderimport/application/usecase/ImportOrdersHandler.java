package com.example.orderimport.application.usecase;

import com.example.orderimport.application.model.ImportResult;
import com.example.orderimport.application.model.OrderOverview;
import com.example.orderimport.application.port.in.ImportOrdersCommand;
import com.example.orderimport.application.port.in.ImportOrdersUseCase;
import com.example.orderimport.application.port.out.CatalogPort;
import com.example.orderimport.application.port.out.OrderSourcePort;
import java.util.ArrayList;
import java.util.List;

/**
 * Imports orders: fetches every order from the source and keeps those whose product is in the catalog.
 */
public class ImportOrdersHandler implements ImportOrdersUseCase {

    private final OrderSourcePort orderSource;
    private final CatalogPort catalog;

    /**
     * Creates the handler.
     *
     * @param orderSource order source
     * @param catalog     catalog
     */
    public ImportOrdersHandler(final OrderSourcePort orderSource, final CatalogPort catalog) {
        this.orderSource = orderSource;
        this.catalog = catalog;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImportResult execute(final ImportOrdersCommand command) {
        final List<OrderOverview> imported = new ArrayList<>();
        final List<String> rejected = new ArrayList<>();
        for (final String number : command.orderNumbers()) {
            orderSource.fetch(command.source(), number)
                .filter(order -> catalog.exists(order.product()))
                .ifPresentOrElse(imported::add, () -> rejected.add(number));
        }
        return new ImportResult(imported, rejected);
    }
}
