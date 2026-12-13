package com.example.events.config.carrier;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.springframework.beans.factory.annotation.Value;

/**
 * Hands parcels to the carrier: the address of the carrier from a constructor parameter without default, the time
 * limit from a field with a default of MicroProfile Config, the address of the tracking from Spring with a default.
 */
public class CarrierClient {

    @ConfigProperty(name = "carrier.timeout", defaultValue = "5s")
    String timeout;

    @Value("${tracking.endpoint:https://tracking.example.com}")
    private String tracking;

    private final String url;

    /**
     * Creates the client.
     *
     * @param url address of the carrier
     */
    public CarrierClient(@ConfigProperty(name = "carrier.url") final String url) {
        this.url = url;
    }

    /**
     * Where a parcel is handed over and tracked.
     *
     * @param parcel the parcel
     * @return the addresses
     */
    public String handOver(final String parcel) {
        return url + "/" + parcel + " (" + timeout + ", " + tracking + ")";
    }
}
