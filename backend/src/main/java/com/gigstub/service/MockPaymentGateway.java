package com.gigstub.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Simulated payment gateway with built-in idempotency key deduplication so retried
 * charges for the same idempotency key return the identical outcome without double-charging.
 */
@Service
public class MockPaymentGateway {

    public enum Outcome {
        SUCCEEDED,
        FAILED,
        TIMEOUT
    }

    public record ChargeResult(
            Outcome outcome,
            String gatewayRef,
            String failureReason) {
    }

    private final Map<String, ChargeResult> chargeLedger = new ConcurrentHashMap<>();

    public ChargeResult charge(String idempotencyKey, long amountPaise, String paymentMethodToken) {
        return chargeLedger.computeIfAbsent(idempotencyKey, key -> executeCharge(amountPaise, paymentMethodToken));
    }

    private ChargeResult executeCharge(long amountPaise, String paymentMethodToken) {
        if (amountPaise <= 0) {
            return new ChargeResult(Outcome.FAILED, null, "Invalid charge amount");
        }
        String token = paymentMethodToken == null ? "" : paymentMethodToken.trim();
        if ("tok_fail".equalsIgnoreCase(token)) {
            return new ChargeResult(Outcome.FAILED, null, "Card declined by mock issuing bank");
        }
        if ("tok_timeout".equalsIgnoreCase(token)) {
            return new ChargeResult(Outcome.TIMEOUT, null, "Gateway did not respond in time");
        }
        String ref = "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return new ChargeResult(Outcome.SUCCEEDED, ref, null);
    }
}
