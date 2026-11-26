package com.anisha.payflow.payment.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Payment lifecycle as an explicit state machine.
 * AUTHORIZED -> CAPTURED | VOIDED
 * CAPTURED -> PARTIALLY_REFUNDED | REFUNDED
 * PARTIALLY_REFUNDED -> PARTIALLY_REFUNDED | REFUNDED
 * DECLINED, VOIDED and REFUNDED are terminal.
 */
public enum PaymentStatus {
    AUTHORIZED, CAPTURED, PARTIALLY_REFUNDED, REFUNDED, DECLINED, VOIDED;

    public Set<PaymentStatus> allowedNext() {
        return switch (this) {
            case AUTHORIZED -> EnumSet.of(CAPTURED, VOIDED);
            case CAPTURED -> EnumSet.of(PARTIALLY_REFUNDED, REFUNDED);
            case PARTIALLY_REFUNDED -> EnumSet.of(PARTIALLY_REFUNDED, REFUNDED);
            case REFUNDED, DECLINED, VOIDED -> EnumSet.noneOf(PaymentStatus.class);
        };
    }

    public boolean canTransitionTo(PaymentStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isTerminal() {
        return allowedNext().isEmpty();
    }
}
