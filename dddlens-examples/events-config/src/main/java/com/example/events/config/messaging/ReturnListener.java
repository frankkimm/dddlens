package com.example.events.config.messaging;

import org.springframework.jms.annotation.JmsListener;

/**
 * Receives returned parcels; the key is not in the configuration files, its default in the code applies.
 */
public class ReturnListener {

    /**
     * Receives a return.
     *
     * @param parcel the parcel
     */
    @JmsListener(destination = "${returns.queue:returns}")
    public void returned(final String parcel) {
        // Nothing runs.
    }
}
