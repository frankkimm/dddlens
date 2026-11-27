package com.example.orderimport.application.model;

import java.util.List;

/**
 * Result of an import.
 *
 * @param imported overviews of the imported orders
 * @param rejected numbers of rejected orders
 */
public record ImportResult(List<OrderOverview> imported, List<String> rejected) {
}
