package com.example.orders.client;

import org.springframework.web.client.RestTemplate;

/**
 * Calls the routing service of a partner over HTTP; the address is a constant.
 */
public class RoutingClient {

    private static final String ROUTES = "http://routing.example.com:8080/routes/{order}";

    private final RestTemplate rest;

    /**
     * Creates the client.
     *
     * @param rest the HTTP client
     */
    public RoutingClient(final RestTemplate rest) {
        this.rest = rest;
    }

    /**
     * Fetches the route of an order.
     *
     * @param order identity of the order
     * @return the route
     */
    public String route(final long order) {
        return rest.getForObject(ROUTES, String.class, order);
    }
}
