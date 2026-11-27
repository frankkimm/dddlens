package com.example.order.application;

/**
 * Implementation of the use case; gets its role only through the heuristic inheritRoleToSubtypes.
 */
public class PlaceOrderHandler implements PlaceOrderUseCase {

    /**
     * {@inheritDoc}.
     */
    @Override
    public void execute(final String customer) {
        // example
    }
}
