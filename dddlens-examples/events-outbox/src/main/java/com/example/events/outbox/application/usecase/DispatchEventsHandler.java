package com.example.events.outbox.application.usecase;

import com.example.events.outbox.application.port.in.DispatchEventsUseCase;
import com.example.events.outbox.application.port.out.EventSenderPort;
import com.example.events.outbox.application.port.out.OutboxPort;

/**
 * Sends the due entries of the outbox and marks them as sent.
 */
public class DispatchEventsHandler implements DispatchEventsUseCase {

    private final OutboxPort outbox;

    private final EventSenderPort sender;

    /**
     * Creates the handler.
     *
     * @param outbox the outbox
     * @param sender sends to the broker
     */
    public DispatchEventsHandler(final OutboxPort outbox, final EventSenderPort sender) {
        this.outbox = outbox;
        this.sender = sender;
    }

    @Override
    public void execute() {
        for (final String[] entry : outbox.findDue()) {
            sender.send(entry[1]);
            outbox.markSent(Long.parseLong(entry[0]));
        }
    }
}
