package de.kimmlingen.dddlens.adapter.out.bytecode.fixture;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Test fixture: an order with an identity, lines and an optional note.
 */
public class FixtureOrder {

    private static final int MAX_LINES = 10;

    private final FixtureOrderId id;
    private final List<FixtureOrderLine> lines = new ArrayList<>();
    private Optional<String> note = Optional.empty();

    /**
     * Creates the order.
     *
     * @param id identity
     */
    public FixtureOrder(final FixtureOrderId id) {
        this.id = id;
    }

    /**
     * Adds a line.
     *
     * @param line the line
     */
    public void addLine(final FixtureOrderLine line) {
        if (lines.size() < MAX_LINES) {
            lines.add(line);
        }
        final Runnable anonymous = new Runnable() {
            @Override
            public void run() {
                note = Optional.of(id.value());
            }
        };
        anonymous.run();
    }

    /**
     * Sums the amounts of all lines.
     *
     * @return the total amount
     */
    public int total() {
        return lines.stream().mapToInt(line -> line.amount()).sum();
    }
}
