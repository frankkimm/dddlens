package com.example.events.config.carrier;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * The settings of the shipping below {@code shipping}: the carrier must be set, the number of attempts has a default.
 */
@ConfigMapping(prefix = "shipping")
public interface ShippingSettings {

    /**
     * The carrier.
     *
     * @return its name
     */
    String carrier();

    /**
     * How often a handover is tried.
     *
     * @return the number of attempts
     */
    @WithName("attempts")
    @WithDefault("3")
    int maxAttempts();
}
