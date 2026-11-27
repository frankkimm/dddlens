package com.example.billing.persistence;

import com.example.billing.application.Payments;
import com.example.billing.domain.Payment;

/**
 * Stores payments with Spring Data.
 */
public class PaymentRepositoryAdapter implements Payments {

    private final PaymentJpaRepository repository;

    /**
     * Creates the adapter.
     *
     * @param repository the Spring Data repository
     */
    public PaymentRepositoryAdapter(final PaymentJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(final Payment payment) {
        repository.save(new PaymentEntity(payment.id().value(), payment.amount()));
    }
}
