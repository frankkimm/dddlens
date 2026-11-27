package de.kimmlingen.dddlens.adapter.out.bytecode.fixture;

import java.util.List;

/**
 * Record with a method that makes calls; its generated methods pass handles of its fields.
 *
 * @param lines lines to sum up
 */
public record FixtureTotals(List<FixtureOrderLine> lines) {

    /**
     * Sums up the lines.
     *
     * @return the number of lines
     */
    public int count() {
        return lines.size();
    }
}
