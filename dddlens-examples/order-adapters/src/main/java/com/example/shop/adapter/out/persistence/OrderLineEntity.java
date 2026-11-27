package com.example.shop.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Table row of an order line.
 */
@Entity
@Table(name = "order_line")
public class OrderLineEntity {

    @Id
    private UUID id;

    @Column(name = "order_id")
    private UUID orderId;

    private String product;

    private int quantity;
}
