package com.example.shop.application.usecase;

import com.example.shop.application.port.in.CancelOrderUseCase;
import com.example.shop.application.port.out.CancellationPort;
import com.example.shop.domain.OrderId;

/**
 * Cancels an order by recording the cancellation.
 */
public class CancelOrderHandler implements CancelOrderUseCase {

    private final CancellationPort cancellations;

    /**
     * Creates the handler.
     *
     * @param cancellations where cancellations are recorded
     */
    public CancelOrderHandler(final CancellationPort cancellations) {
        this.cancellations = cancellations;
    }

    @Override
    public void execute(final OrderId id) {
        cancellations.record(id);
    }
}
