package com.example.payment.application.usecase;

import com.example.payment.application.port.in.PayCommand;
import com.example.payment.application.port.in.PayUseCase;
import com.example.payment.application.port.out.BankPort;
import com.example.payment.client.bank.model.Transfer;
import com.example.payment.domain.Payment;
import com.example.payment.domain.PaymentId;
import java.util.UUID;

/**
 * Pays an order by a bank transfer.
 */
public class PayHandler implements PayUseCase {

    private final BankPort bank;

    /**
     * Creates the handler.
     *
     * @param bank access to the bank
     */
    public PayHandler(final BankPort bank) {
        this.bank = bank;
    }

    @Override
    public PaymentId execute(final PayCommand command) {
        final Payment payment = new Payment(new PaymentId(UUID.randomUUID()), command.order(), command.amount());
        bank.transfer(new Transfer(payment.order(), payment.amount()));
        return payment.id();
    }
}
