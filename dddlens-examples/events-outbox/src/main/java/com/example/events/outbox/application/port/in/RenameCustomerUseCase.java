package com.example.events.outbox.application.port.in;

/**
 * Renames a customer.
 */
public interface RenameCustomerUseCase {

    /**
     * Renames a customer.
     *
     * @param command the command
     */
    void execute(RenameCustomerCommand command);
}
