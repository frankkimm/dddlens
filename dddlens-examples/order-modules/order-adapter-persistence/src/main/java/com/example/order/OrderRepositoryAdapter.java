package com.example.order;

/**
 * Stores orders with Spring Data.
 */
public class OrderRepositoryAdapter implements Orders {

    private final OrderJpaRepository repository;

    /**
     * Creates the adapter.
     *
     * @param repository the Spring Data repository
     */
    public OrderRepositoryAdapter(final OrderJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(final Order order) {
        repository.save(new OrderEntity(order.id().value()));
    }

    @Override
    public boolean exists(final OrderId id) {
        return repository.existsById(id.value());
    }
}
