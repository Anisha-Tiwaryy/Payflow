package com.anisha.payflow.payment.service;

import com.anisha.payflow.payment.domain.Payment;
import com.anisha.payflow.payment.domain.PaymentStatus;
import com.anisha.payflow.payment.ledger.LedgerClient;
import com.anisha.payflow.payment.ledger.LedgerUnavailableException;
import com.anisha.payflow.payment.repository.PaymentRepository;
import com.anisha.payflow.payment.risk.RiskEngine;
import com.anisha.payflow.payment.service.PaymentService.AuthorizeCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final Instant START_OF_DAY = Instant.parse("2026-11-26T00:00:00Z");

    @Mock PaymentRepository repository;
    @Mock LedgerClient ledgerClient;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        RiskEngine risk = new RiskEngine(new RiskEngine.Limits(
                new BigDecimal("200000"), new BigDecimal("500000"), 10, Set.of("INR", "USD")));
        service = new PaymentService(repository, risk, ledgerClient, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private AuthorizeCommand cmd(String amount, String currency) {
        return new AuthorizeCommand("cust-1", "merch-1", new BigDecimal(amount), currency);
    }

    @Test
    void authorizesNewPaymentUsingTodaysTotals() {
        when(repository.findByIdempotencyKey("k1")).thenReturn(Optional.empty());
        when(repository.sumAmountSince("cust-1", START_OF_DAY, PaymentStatus.DECLINED)).thenReturn(BigDecimal.ZERO);
        when(repository.countByCustomerIdAndCreatedAtGreaterThanEqualAndStatusNot("cust-1", START_OF_DAY,
                PaymentStatus.DECLINED)).thenReturn(0L);
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentService.AuthorizeResult result = service.authorize("k1", cmd("2500", "INR"));

        assertThat(result.replayed()).isFalse();
        assertThat(result.payment().getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void storesDeclinedPaymentWithReasonWhenRiskRulesFail() {
        when(repository.findByIdempotencyKey("k2")).thenReturn(Optional.empty());
        when(repository.sumAmountSince(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(repository.countByCustomerIdAndCreatedAtGreaterThanEqualAndStatusNot(any(), any(), any())).thenReturn(0L);
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        Payment p = service.authorize("k2", cmd("100", "EUR")).payment();

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.DECLINED);
        assertThat(p.getDeclineReason()).contains("CURRENCY_NOT_SUPPORTED");
    }

    @Test
    void sameIdempotencyKeyAndBodyReturnsStoredPaymentWithoutCharging() {
        Payment stored = Payment.authorized("k3", "cust-1", "merch-1", new BigDecimal("2500"), "INR", NOW);
        when(repository.findByIdempotencyKey("k3")).thenReturn(Optional.of(stored));

        PaymentService.AuthorizeResult result = service.authorize("k3", cmd("2500.00", "INR"));

        assertThat(result.replayed()).isTrue();
        assertThat(result.payment()).isSameAs(stored);
        verify(repository, never()).save(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentBodyIsConflict() {
        Payment stored = Payment.authorized("k4", "cust-1", "merch-1", new BigDecimal("2500"), "INR", NOW);
        when(repository.findByIdempotencyKey("k4")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.authorize("k4", cmd("9999", "INR")))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void capturePostsBalancedLedgerEventWithStableReference() {
        Payment p = Payment.authorized("k5", "cust-1", "merch-1", new BigDecimal("800"), "INR", NOW);
        when(repository.findById(p.getId())).thenReturn(Optional.of(p));
        when(repository.save(p)).thenReturn(p);

        service.capture(p.getId(), null);

        verify(ledgerClient).post(eq(p.getId()), eq(LedgerClient.EventType.CAPTURE),
                eq(new BigDecimal("800.00")), eq("INR"), eq(p.getId() + ":capture"));
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void ledgerFailureStopsCaptureFromBeingSaved() {
        Payment p = Payment.authorized("k6", "cust-1", "merch-1", new BigDecimal("800"), "INR", NOW);
        when(repository.findById(p.getId())).thenReturn(Optional.of(p));
        doThrow(new LedgerUnavailableException("down", null))
                .when(ledgerClient).post(any(), any(), any(), anyString(), anyString());

        assertThatThrownBy(() -> service.capture(p.getId(), null)).isInstanceOf(LedgerUnavailableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void refundPostsRefundEventForRequestedAmount() {
        Payment p = Payment.authorized("k7", "cust-1", "merch-1", new BigDecimal("800"), "INR", NOW);
        p.capture(null, NOW);
        when(repository.findById(p.getId())).thenReturn(Optional.of(p));
        when(repository.save(p)).thenReturn(p);

        service.refund(p.getId(), new BigDecimal("300"));

        verify(ledgerClient).post(eq(p.getId()), eq(LedgerClient.EventType.REFUND),
                eq(new BigDecimal("300.00")), eq("INR"), anyString());
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    @Test
    void unknownPaymentIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(id)).isInstanceOf(PaymentNotFoundException.class);
    }
}
