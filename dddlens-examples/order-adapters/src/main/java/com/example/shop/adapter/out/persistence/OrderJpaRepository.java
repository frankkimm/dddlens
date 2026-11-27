package com.example.shop.adapter.out.persistence;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;

/**
 * Database access for orders and their lines.
 */
public class OrderJpaRepository {

    private final EntityManager entityManager;

    /**
     * Creates the repository.
     *
     * @param entityManager entity manager
     */
    public OrderJpaRepository(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Stores an order with its lines.
     *
     * @param order the order
     * @param lines its lines
     */
    public void persist(final OrderEntity order, final List<OrderLineEntity> lines) {
        entityManager.persist(order);
        lines.forEach(entityManager::persist);
    }

    /**
     * Finds an order.
     *
     * @param id identity value
     * @return the order or {@code null}
     */
    public OrderEntity find(final UUID id) {
        return entityManager.find(OrderEntity.class, id);
    }
}
