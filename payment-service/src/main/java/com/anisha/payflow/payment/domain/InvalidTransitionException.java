package com.anisha.payflow.payment.domain;

public class InvalidTransitionException extends RuntimeException {
    public InvalidTransitionException(PaymentStatus from, PaymentStatus to) {
        super("Cannot move payment from " + from + " to " + to);
    }
}
