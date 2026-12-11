package com.example.events.outbox.application.usecase;

import com.example.events.outbox.application.port.in.ReconcileChangesUseCase;
import com.example.events.outbox.application.port.out.CheckpointPort;
import com.example.events.outbox.application.port.out.CustomerRepository;
import com.example.events.outbox.application.port.out.EventSerializerPort;
import com.example.events.outbox.application.port.out.OutboxPort;
import com.example.events.outbox.domain.Customer;
import com.example.events.outbox.domain.CustomerRenamed;

/**
 * Reads the checkpoints and the current customers, writes their events to the outbox and removes the checkpoints.
 */
public class ReconcileChangesHandler implements ReconcileChangesUseCase {

    private final CheckpointPort checkpoints;

    private final CustomerRepository customers;

    private final EventSerializerPort serializer;

    private final OutboxPort outbox;

    /**
     * Creates the handler.
     *
     * @param checkpoints the checkpoints
     * @param customers   the customers
     * @param serializer  writes the events
     * @param outbox      the outbox
     */
    public ReconcileChangesHandler(final CheckpointPort checkpoints, final CustomerRepository customers,
            final EventSerializerPort serializer, final OutboxPort outbox) {
        this.checkpoints = checkpoints;
        this.customers = customers;
        this.serializer = serializer;
        this.outbox = outbox;
    }

    @Override
    public void execute() {
        for (final String id : checkpoints.findPending()) {
            final Customer customer = customers.load(id);
            outbox.appendEntry(serializer.serialize(new CustomerRenamed(customer.id().value(), customer.name())));
            checkpoints.deleteCheckpoint(id);
        }
    }
}
