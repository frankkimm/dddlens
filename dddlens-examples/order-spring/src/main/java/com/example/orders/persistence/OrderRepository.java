package com.example.orders.persistence;

import org.springframework.data.repository.CrudRepository;

/**
 * Repository of Spring Data for the stored orders.
 */
public interface OrderRepository extends CrudRepository<OrderEntity, Long> {
}
