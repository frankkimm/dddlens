package com.example.order.domain;

import org.jmolecules.ddd.types.Identifier;

/**
 * Identity of an order (jMolecules interface).
 *
 * @param value the value
 */
public record OrderId(String value) implements Identifier {
}
