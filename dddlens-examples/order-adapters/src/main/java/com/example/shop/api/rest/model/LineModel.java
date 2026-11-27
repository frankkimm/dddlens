package com.example.shop.api.rest.model;

/**
 * Line of an order request.
 */
public class LineModel {

    private String product;
    private Integer quantity;
    private LineKind kind;

    /**
     * Returns the product.
     *
     * @return the product name
     */
    public String getProduct() {
        return product;
    }

    /**
     * Returns the quantity.
     *
     * @return the quantity
     */
    public Integer getQuantity() {
        return quantity;
    }

    /**
     * Returns the kind.
     *
     * @return the kind
     */
    public LineKind getKind() {
        return kind;
    }
}
