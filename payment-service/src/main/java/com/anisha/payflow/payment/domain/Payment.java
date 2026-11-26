package com.anisha.payflow.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Payment aggregate. All money rules live here so they can be unit tested
 * without Spring: capture at most the authorized amount, refund at most what
 * was captured, and every status change goes through the state machine.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(name = "customer_id", nullable = false, length = 64)
    private String customerId;

    @Column(name = "merchant_id", nullable = false, length = 64)
    private String merchantId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "captured_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal capturedAmount = BigDecimal.ZERO;

    @Column(name = "refunded_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PaymentStatus status;

    @Column(name = "decline_reason", length = 255)
    private String declineReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Payment() {
        // for JPA
    }

    private Payment(String idempotencyKey, String customerId, String merchantId,
                    BigDecimal amount, String currency, PaymentStatus status,
                    String declineReason, Instant now) {
        this.id = UUID.randomUUID();
        this.idempotencyKey = idempotencyKey;
        this.customerId = customerId;
        this.merchantId = merchantId;
        this.amount = money(amount);
        this.currency = currency;
        this.status = status;
        this.declineReason = declineReason;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Payment authorized(String idempotencyKey, String customerId, String merchantId,
                                     BigDecimal amount, String currency, Instant now) {
        requirePositive(amount);
        return new Payment(idempotencyKey, customerId, merchantId, amount, currency,
                PaymentStatus.AUTHORIZED, null, now);
    }

    public static Payment declined(String idempotencyKey, String customerId, String merchantId,
                                   BigDecimal amount, String currency, String reason, Instant now) {
        requirePositive(amount);
        return new Payment(idempotencyKey, customerId, merchantId, amount, currency,
                PaymentStatus.DECLINED, reason, now);
    }

    /** Captures part or all of the authorized amount. A null amount captures the full authorization. */
    public BigDecimal capture(BigDecimal requested, Instant now) {
        BigDecimal toCapture = requested == null ? amount : money(requested);
        requirePositive(toCapture);
        if (toCapture.compareTo(amount) > 0) {
            throw new IllegalArgumentException("Capture amount " + toCapture + " exceeds authorized amount " + amount);
        }
        moveTo(PaymentStatus.CAPTURED, now);
        this.capturedAmount = toCapture;
        return toCapture;
    }

    public BigDecimal refund(BigDecimal requested, Instant now) {
        BigDecimal refundable = capturedAmount.subtract(refundedAmount);
        BigDecimal toRefund = requested == null ? refundable : money(requested);
        requirePositive(toRefund);
        if (toRefund.compareTo(refundable) > 0) {
            throw new IllegalArgumentException("Refund amount " + toRefund + " exceeds refundable amount " + refundable);
        }
        BigDecimal newRefunded = refundedAmount.add(toRefund);
        PaymentStatus next = newRefunded.compareTo(capturedAmount) == 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        moveTo(next, now);
        this.refundedAmount = newRefunded;
        return toRefund;
    }

    public void voidAuthorization(Instant now) {
        moveTo(PaymentStatus.VOIDED, now);
    }

    /** True when a retried request carries the same business payload as the stored payment. */
    public boolean sameRequestAs(String customerId, String merchantId, BigDecimal amount, String currency) {
        return this.customerId.equals(customerId)
                && this.merchantId.equals(merchantId)
                && this.amount.compareTo(money(amount)) == 0
                && this.currency.equals(currency);
    }

    private void moveTo(PaymentStatus next, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new InvalidTransitionException(status, next);
        }
        this.status = next;
        this.updatedAt = now;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_EVEN);
    }

    private static void requirePositive(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getCustomerId() { return customerId; }
    public String getMerchantId() { return merchantId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public PaymentStatus getStatus() { return status; }
    public String getDeclineReason() { return declineReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
