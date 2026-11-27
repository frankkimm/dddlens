package com.example.shop.adapter.out.persistence;

import com.example.shop.application.model.OrderSummary;
import com.example.shop.application.port.out.OrderQueryPort;
import com.example.shop.application.port.out.OrderRepository;
import com.example.shop.domain.Order;
import com.example.shop.domain.OrderId;
import java.util.List;
import java.util.Optional;

/**
 * Stores and reads orders in the database.
 */
public class OrderPersistenceAdapter implements OrderRepository, OrderQueryPort {

    private final OrderJpaRepository repository;
    private final OrderEntityMapper mapper;

    /**
     * Creates the adapter.
     *
     * @param repository database access
     * @param mapper     maps rows
     */
    public OrderPersistenceAdapter(final OrderJpaRepository repository, final OrderEntityMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public void save(final Order order) {
        repository.persist(mapper.toEntity(order), List.of());
    }

    @Override
    public Optional<OrderSummary> find(final OrderId id) {
        return Optional.ofNullable(repository.find(id.value())).map(mapper::toSummary);
    }
}
