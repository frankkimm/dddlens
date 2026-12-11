package com.example.events.outbox.adapter.out.persistence;

import com.example.events.outbox.application.port.out.CheckpointPort;
import jakarta.persistence.EntityManager;
import java.util.List;

/**
 * Notes the changed customers in the table customer_checkpoint.
 */
public class CheckpointPersistenceAdapter implements CheckpointPort {

    private final EntityManager entityManager;

    /**
     * Creates the adapter.
     *
     * @param entityManager entity manager
     */
    public CheckpointPersistenceAdapter(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void addCheckpoint(final String customer) {
        final CheckpointEntity entity = new CheckpointEntity();
        entity.customer = customer;
        entityManager.persist(entity);
    }

    @Override
    public List<String> findPending() {
        return entityManager.createQuery("select c.customer from CheckpointEntity c", String.class).getResultList();
    }

    @Override
    public void deleteCheckpoint(final String customer) {
        entityManager.remove(entityManager.find(CheckpointEntity.class, customer));
    }
}
