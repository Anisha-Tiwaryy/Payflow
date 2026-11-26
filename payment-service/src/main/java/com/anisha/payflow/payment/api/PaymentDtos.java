package com.anisha.payflow.payment.api;

import com.anisha.payflow.payment.domain.Payment;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() { }

    public record CreatePaymentRequest(
            @NotBlank @Size(max = 64) String customerId,
            @NotBlank @Size(max = 64) String merchantId,
            @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be an ISO 4217 code like INR") String currency) { }

    /** Optional body for capture and refund. A missing amount means "the full remaining amount". */
    public record AmountRequest(@DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) { }

    public record PaymentResponse(UUID id, String status, String customerId, String merchantId,
                                  BigDecimal amount, String currency, BigDecimal capturedAmount,
                                  BigDecimal refundedAmount, String declineReason,
                                  Instant createdAt, Instant updatedAt) {
        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getStatus().name(), p.getCustomerId(), p.getMerchantId(),
                    p.getAmount(), p.getCurrency(), p.getCapturedAmount(), p.getRefundedAmount(),
                    p.getDeclineReason(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }
}
