package de.kimmlingen.dddlens.adapter.out.bytecode.fixture;

/**
 * Test fixture: a line of an order.
 *
 * @param product product name
 * @param amount  amount
 */
public record FixtureOrderLine(String product, int amount) {
}
