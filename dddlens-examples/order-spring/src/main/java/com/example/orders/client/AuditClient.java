package com.example.orders.client;

import org.springframework.web.client.RestTemplate;

/**
 * Sends audit entries to an address that is only known at run time.
 */
public class AuditClient {

    private final RestTemplate rest;

    private final String address;

    /**
     * Creates the client.
     *
     * @param rest    the HTTP client
     * @param address the address of the audit service
     */
    public AuditClient(final RestTemplate rest, final String address) {
        this.rest = rest;
        this.address = address;
    }

    /**
     * Records an entry.
     *
     * @param entry the entry
     */
    public void record(final String entry) {
        rest.postForObject(address, entry, Void.class);
    }
}
