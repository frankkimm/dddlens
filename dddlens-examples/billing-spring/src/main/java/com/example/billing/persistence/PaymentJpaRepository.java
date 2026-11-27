package com.example.billing.persistence;

import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data repository of the payments.
 */
public interface PaymentJpaRepository extends CrudRepository<PaymentEntity, String> {
}
