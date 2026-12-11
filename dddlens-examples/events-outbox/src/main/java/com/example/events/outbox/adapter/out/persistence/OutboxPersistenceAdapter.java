package com.example.events.outbox.adapter.out.persistence;

import com.example.events.outbox.application.port.out.OutboxPort;
import jakarta.persistence.EntityManager;
import java.util.List;

/**
 * Holds the events in the table outbox.
 */
public class OutboxPersistenceAdapter implements OutboxPort {

    private final EntityManager entityManager;

    /**
     * Creates the adapter.
     *
     * @param entityManager entity manager
     */
    public OutboxPersistenceAdapter(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void appendEntry(final String payload) {
        final OutboxEntity entity = new OutboxEntity();
        entity.payload = payload;
        entityManager.persist(entity);
    }

    @Override
    public List<String[]> findDue() {
        return entityManager.createQuery("select o from OutboxEntity o where o.sent = false", OutboxEntity.class)
            .getResultList().stream().map(entry -> new String[] {String.valueOf(entry.id), entry.payload}).toList();
    }

    @Override
    public void markSent(final long entry) {
        final OutboxEntity entity = entityManager.find(OutboxEntity.class, entry);
        entity.sent = true;
        entityManager.merge(entity);
    }
}
