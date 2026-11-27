package com.example.shop.adapter.out.persistence;

import com.example.shop.application.model.OrderSummary;
import com.example.shop.domain.Order;
import org.mapstruct.Mapper;

/**
 * Maps orders to table rows.
 */
@Mapper
public interface OrderEntityMapper {

    /**
     * Maps an order to its row.
     *
     * @param order the order
     * @return the row
     */
    OrderEntity toEntity(Order order);

    /**
     * Maps a row to a summary.
     *
     * @param entity the row
     * @return the summary
     */
    OrderSummary toSummary(OrderEntity entity);
}
