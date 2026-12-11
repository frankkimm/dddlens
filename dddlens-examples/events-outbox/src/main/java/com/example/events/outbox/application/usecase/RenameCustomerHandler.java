package com.example.events.outbox.application.usecase;

import com.example.events.outbox.application.port.in.RenameCustomerCommand;
import com.example.events.outbox.application.port.in.RenameCustomerUseCase;
import com.example.events.outbox.application.port.out.CheckpointPort;
import com.example.events.outbox.application.port.out.CustomerRepository;

/**
 * Renames a customer and notes the change.
 */
public class RenameCustomerHandler implements RenameCustomerUseCase {

    private final CustomerRepository customers;

    private final CheckpointPort checkpoints;

    /**
     * Creates the handler.
     *
     * @param customers   the customers
     * @param checkpoints the checkpoints
     */
    public RenameCustomerHandler(final CustomerRepository customers, final CheckpointPort checkpoints) {
        this.customers = customers;
        this.checkpoints = checkpoints;
    }

    @Override
    public void execute(final RenameCustomerCommand command) {
        customers.save(customers.load(command.customer()).rename(command.name()));
        checkpoints.addCheckpoint(command.customer());
    }
}
