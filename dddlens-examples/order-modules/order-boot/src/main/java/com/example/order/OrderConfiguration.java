package com.example.order;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the modules.
 */
@Configuration
public class OrderConfiguration {

    /**
     * Creates the use case.
     *
     * @param repository the Spring Data repository
     * @return the use case
     */
    @Bean
    public PlaceOrder placeOrder(final OrderJpaRepository repository) {
        return new PlaceOrderService(new OrderRepositoryAdapter(repository));
    }

    /**
     * Creates the use case that checks orders.
     *
     * @param repository the Spring Data repository
     * @return the use case
     */
    @Bean
    public CheckOrder checkOrder(final OrderJpaRepository repository) {
        return new CheckOrderService(new OrderRepositoryAdapter(repository));
    }
}
