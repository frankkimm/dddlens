package com.example.order;

import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data repository of the orders.
 */
public interface OrderJpaRepository extends CrudRepository<OrderEntity, Long> {
}
