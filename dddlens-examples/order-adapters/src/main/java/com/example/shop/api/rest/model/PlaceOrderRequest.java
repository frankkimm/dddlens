package com.example.shop.api.rest.model;

import java.util.List;

/**
 * Request to place an order.
 */
public class PlaceOrderRequest {

    private String customer;
    private List<LineModel> lines;

    /**
     * Returns the customer.
     *
     * @return the customer name
     */
    public String getCustomer() {
        return customer;
    }

    /**
     * Returns the lines.
     *
     * @return the lines
     */
    public List<LineModel> getLines() {
        return lines;
    }
}
