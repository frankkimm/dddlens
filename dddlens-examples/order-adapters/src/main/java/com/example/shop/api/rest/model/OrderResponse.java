package com.example.shop.api.rest.model;

/**
 * Order returned by the REST interface.
 */
public class OrderResponse {

    private String id;
    private String customer;
    private Integer totalQuantity;

    /**
     * Returns the identity value.
     *
     * @return the identity
     */
    public String getId() {
        return id;
    }

    /**
     * Returns the customer.
     *
     * @return the customer name
     */
    public String getCustomer() {
        return customer;
    }

    /**
     * Returns the total quantity.
     *
     * @return the total quantity
     */
    public Integer getTotalQuantity() {
        return totalQuantity;
    }
}
