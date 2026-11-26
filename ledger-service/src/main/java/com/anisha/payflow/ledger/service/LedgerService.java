package com.anisha.payflow.ledger.service;

import com.anisha.payflow.ledger.domain.Direction;
import com.anisha.payflow.ledger.domain.LedgerBalancer;
import com.anisha.payflow.ledger.domain.LedgerEntry;
import com.anisha.payflow.ledger.domain.TransactionType;
import com.anisha.payflow.ledger.repository.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class LedgerService {

    public record PostResult(UUID transactionId, List<LedgerEntry> entries, boolean replayed) { }

    public record Balance(String account, String currency, BigDecimal debits, BigDecimal credits, BigDecimal net) { }

    private final LedgerEntryRepository repository;
    private final Clock clock;

    public LedgerService(LedgerEntryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Posts a balanced transaction. A repeated reference returns the original entries (idempotent). */
    @Transactional
    public PostResult post(UUID paymentId, TransactionType type, BigDecimal amount, String currency, String reference) {
        List<LedgerEntry> existing = repository.findByReference(reference);
        if (!existing.isEmpty()) {
            return new PostResult(existing.get(0).getTransactionId(), existing, true);
        }
        BigDecimal money = amount.setScale(2, RoundingMode.HALF_EVEN);
        List<LedgerBalancer.Line> lines = LedgerBalancer.linesFor(type, money);
        LedgerBalancer.validate(lines);

        UUID transactionId = UUID.randomUUID();
        Instant now = clock.instant();
        List<LedgerEntry> entries = lines.stream()
                .map(line -> new LedgerEntry(transactionId, paymentId, reference, type, line, currency, now))
                .toList();
        return new PostResult(transactionId, repository.saveAll(entries), false);
    }

    @Transactional(readOnly = true)
    public Balance balance(String account, String currency) {
        BigDecimal debits = repository.total(account, Direction.DEBIT, currency);
        BigDecimal credits = repository.total(account, Direction.CREDIT, currency);
        return new Balance(account, currency, debits, credits, credits.subtract(debits));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> entriesForPayment(UUID paymentId) {
        return repository.findByPaymentIdOrderByCreatedAtAsc(paymentId);
    }
}
