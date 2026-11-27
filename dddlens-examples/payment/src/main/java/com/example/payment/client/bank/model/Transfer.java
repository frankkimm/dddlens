package com.example.payment.client.bank.model;

/**
 * Transfer in the model of the bank.
 *
 * @param reference reference of the transfer
 * @param amount    amount in cent
 */
public record Transfer(String reference, long amount) {
}
