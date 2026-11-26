package com.anisha.payflow.payment.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");

    private Payment authorized(String amount) {
        return Payment.authorized("key-1", "cust-1", "merch-1", new BigDecimal(amount), "INR", NOW);
    }

    @Test
    void fullCaptureUsesAuthorizedAmount() {
        Payment p = authorized("1500.00");
        BigDecimal captured = p.capture(null, NOW);
        assertThat(captured).isEqualByComparingTo("1500.00");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void partialCaptureIsAllowed() {
        Payment p = authorized("1500.00");
        p.capture(new BigDecimal("1000"), NOW);
        assertThat(p.getCapturedAmount()).isEqualByComparingTo("1000.00");
    }

    @Test
    void captureAboveAuthorizationIsRejected() {
        Payment p = authorized("1500.00");
        assertThatThrownBy(() -> p.capture(new BigDecimal("1500.01"), NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds authorized amount");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void partialRefundsAddUpToFullRefund() {
        Payment p = authorized("1000.00");
        p.capture(null, NOW);
        p.refund(new BigDecimal("400"), NOW);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        p.refund(new BigDecimal("600"), NOW);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(p.getRefundedAmount()).isEqualByComparingTo("1000.00");
    }

    @Test
    void refundAboveCapturedAmountIsRejected() {
        Payment p = authorized("1000.00");
        p.capture(new BigDecimal("700"), NOW);
        assertThatThrownBy(() -> p.refund(new BigDecimal("700.01"), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(p.getRefundedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void refundBeforeCaptureIsRejectedBecauseNothingIsRefundable() {
        Payment p = authorized("1000.00");
        assertThatThrownBy(() -> p.refund(null, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> p.refund(new BigDecimal("10"), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cannotCaptureVoidedPayment() {
        Payment p = authorized("1000.00");
        p.voidAuthorization(NOW);
        assertThatThrownBy(() -> p.capture(null, NOW)).isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void declinedPaymentKeepsReason() {
        Payment p = Payment.declined("k", "c", "m", new BigDecimal("10"), "EUR", "CURRENCY_NOT_SUPPORTED: EUR", NOW);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.DECLINED);
        assertThat(p.getDeclineReason()).contains("CURRENCY_NOT_SUPPORTED");
    }

    @Test
    void nonPositiveAmountIsRejected() {
        assertThatThrownBy(() -> authorized("0")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sameRequestComparesAmountByValue() {
        Payment p = authorized("1500");
        assertThat(p.sameRequestAs("cust-1", "merch-1", new BigDecimal("1500.00"), "INR")).isTrue();
        assertThat(p.sameRequestAs("cust-1", "merch-1", new BigDecimal("1500.50"), "INR")).isFalse();
    }
}
