package com.example.shop.adapter.out.persistence;

import com.example.shop.application.port.out.CancellationPort;
import com.example.shop.domain.OrderId;
import jakarta.persistence.EntityManager;

/**
 * Writes cancellations into the table {@code cancellations}.
 */
public class CancellationAdapter implements CancellationPort {

    private final EntityManager entityManager;

    /**
     * Creates the adapter.
     *
     * @param entityManager the persistence context
     */
    public CancellationAdapter(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void record(final OrderId id) {
        entityManager.persist(new CancellationEntity(id.value()));
    }
}
