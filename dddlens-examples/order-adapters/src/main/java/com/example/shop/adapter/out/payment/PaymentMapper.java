package com.example.shop.adapter.out.payment;

import com.example.shop.client.payment.model.PaymentRequest;
import com.example.shop.domain.OrderId;
import org.mapstruct.Mapper;

/**
 * Maps orders to payment requests.
 */
@Mapper
public interface PaymentMapper {

    /**
     * Maps an order to a payment request.
     *
     * @param id       identity of the order
     * @param quantity charged quantity
     * @return the request
     */
    PaymentRequest toRequest(OrderId id, int quantity);
}
