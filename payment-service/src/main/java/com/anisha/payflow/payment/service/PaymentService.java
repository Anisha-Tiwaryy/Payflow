package com.anisha.payflow.payment.service;

import com.anisha.payflow.payment.domain.Payment;
import com.anisha.payflow.payment.domain.PaymentStatus;
import com.anisha.payflow.payment.ledger.LedgerClient;
import com.anisha.payflow.payment.repository.PaymentRepository;
import com.anisha.payflow.payment.risk.RiskEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    /** Result of an authorize call; {@code replayed} is true when an idempotent retry returned the stored payment. */
    public record AuthorizeResult(Payment payment, boolean replayed) { }

    public record AuthorizeCommand(String customerId, String merchantId, BigDecimal amount, String currency) { }

    private final PaymentRepository repository;
    private final RiskEngine riskEngine;
    private final LedgerClient ledgerClient;
    private final Clock clock;

    public PaymentService(PaymentRepository repository, RiskEngine riskEngine,
                          LedgerClient ledgerClient, Clock clock) {
        this.repository = repository;
        this.riskEngine = riskEngine;
        this.ledgerClient = ledgerClient;
        this.clock = clock;
    }

    @Transactional
    public AuthorizeResult authorize(String idempotencyKey, AuthorizeCommand cmd) {
        Optional<Payment> existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Payment p = existing.get();
            if (!p.sameRequestAs(cmd.customerId(), cmd.merchantId(), cmd.amount(), cmd.currency())) {
                throw new IdempotencyConflictException(idempotencyKey);
            }
            return new AuthorizeResult(p, true);
        }

        Instant now = clock.instant();
        Instant startOfDay = LocalDate.ofInstant(now, ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        BigDecimal spentToday = repository.sumAmountSince(cmd.customerId(), startOfDay, PaymentStatus.DECLINED);
        long countToday = repository.countByCustomerIdAndCreatedAtGreaterThanEqualAndStatusNot(
                cmd.customerId(), startOfDay, PaymentStatus.DECLINED);

        RiskEngine.Decision decision = riskEngine.evaluate(cmd.amount(), cmd.currency(), spentToday, countToday);
        Payment payment = decision.approved()
                ? Payment.authorized(idempotencyKey, cmd.customerId(), cmd.merchantId(), cmd.amount(), cmd.currency(), now)
                : Payment.declined(idempotencyKey, cmd.customerId(), cmd.merchantId(), cmd.amount(), cmd.currency(),
                        decision.summary(), now);
        return new AuthorizeResult(repository.save(payment), false);
    }

    @Transactional
    public Payment capture(UUID id, BigDecimal amount) {
        Payment payment = get(id);
        BigDecimal captured = payment.capture(amount, clock.instant());
        ledgerClient.post(payment.getId(), LedgerClient.EventType.CAPTURE, captured, payment.getCurrency(),
                payment.getId() + ":capture");
        return repository.save(payment);
    }

    @Transactional
    public Payment refund(UUID id, BigDecimal amount) {
        Payment payment = get(id);
        BigDecimal refunded = payment.refund(amount, clock.instant());
        ledgerClient.post(payment.getId(), LedgerClient.EventType.REFUND, refunded, payment.getCurrency(),
                payment.getId() + ":refund:" + UUID.randomUUID());
        return repository.save(payment);
    }

    @Transactional
    public Payment voidAuthorization(UUID id) {
        Payment payment = get(id);
        payment.voidAuthorization(clock.instant());
        return repository.save(payment);
    }

    @Transactional(readOnly = true)
    public Payment get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }
}
