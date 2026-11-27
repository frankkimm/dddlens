package com.example.orderimport.application.port.in;

import java.util.List;

/**
 * Command to import orders from an external source.
 *
 * @param source       name of the source
 * @param orderNumbers numbers of the orders to import
 */
public record ImportOrdersCommand(String source, List<String> orderNumbers) {
}
