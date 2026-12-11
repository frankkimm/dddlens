package com.example.events.outbox.adapter.out.persistence;

import com.example.events.outbox.application.port.out.CustomerRepository;
import com.example.events.outbox.domain.Customer;
import com.example.events.outbox.domain.CustomerId;
import jakarta.persistence.EntityManager;

/**
 * Stores the customers in the table customer.
 */
public class CustomerPersistenceAdapter implements CustomerRepository {

    private final EntityManager entityManager;

    /**
     * Creates the adapter.
     *
     * @param entityManager entity manager
     */
    public CustomerPersistenceAdapter(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Customer load(final String id) {
        final CustomerEntity entity = entityManager.find(CustomerEntity.class, id);
        return new Customer(new CustomerId(entity.id), entity.name);
    }

    @Override
    public void save(final Customer customer) {
        final CustomerEntity entity = new CustomerEntity();
        entity.id = customer.id().value();
        entity.name = customer.name();
        entityManager.merge(entity);
    }
}
