package com.example.shipping.adapter.in.process;

import com.example.shipping.application.port.in.ShipOrderUseCase;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;

/**
 * Performs the steps of the shipping process.
 */
public class ShippingWorkers {

    /** Job type of picking, used by the model and the worker. */
    public static final String PICK = "shipping.pick";

    private final ShipOrderUseCase shipping;

    /**
     * Creates the workers.
     *
     * @param shipping the use case
     */
    public ShippingWorkers(final ShipOrderUseCase shipping) {
        this.shipping = shipping;
    }

    /**
     * Picks the goods; the job type is a constant.
     *
     * @param orderId the order
     */
    @JobWorker(type = PICK)
    public void pick(@Variable final String orderId) {
        shipping.pick(orderId);
    }

    /**
     * Packs the goods; without a type the job type is the name of the method.
     *
     * @param orderId the order
     */
    @JobWorker
    public void pack(@Variable final String orderId) {
        shipping.label(shipping.pack(orderId));
    }

    /**
     * Hands the parcels to the carrier; the model names no step with this job type.
     *
     * @param orderId the order
     */
    @JobWorker(type = "shipping.handover")
    public void handover(@Variable final String orderId) {
        shipping.pick(orderId);
    }
}
