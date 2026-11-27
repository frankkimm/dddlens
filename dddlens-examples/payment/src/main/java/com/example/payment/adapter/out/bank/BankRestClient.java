package com.example.payment.adapter.out.bank;

import com.example.payment.client.bank.BankApi;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of the bank.
 */
@RegisterRestClient(configKey = "bank")
public interface BankRestClient extends BankApi {
}
