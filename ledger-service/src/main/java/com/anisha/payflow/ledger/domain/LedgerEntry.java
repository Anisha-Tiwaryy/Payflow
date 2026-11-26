package com.anisha.payflow.ledger.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One immutable line of a double-entry transaction. Lines are never updated or deleted. */
@Entity
@Table(name = "ledger_entries", indexes = {
        @Index(name = "idx_ledger_reference", columnList = "reference"),
        @Index(name = "idx_ledger_account", columnList = "account")})
public class LedgerEntry {

    @Id
    private UUID id;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(nullable = false, length = 150)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TransactionType type;

    @Column(nullable = false, length = 64)
    private String account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Direction direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    public LedgerEntry(UUID transactionId, UUID paymentId, String reference, TransactionType type,
                       LedgerBalancer.Line line, String currency, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.transactionId = transactionId;
        this.paymentId = paymentId;
        this.reference = reference;
        this.type = type;
        this.account = line.account();
        this.direction = line.direction();
        this.amount = line.amount();
        this.currency = currency;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTransactionId() { return transactionId; }
    public UUID getPaymentId() { return paymentId; }
    public String getReference() { return reference; }
    public TransactionType getType() { return type; }
    public String getAccount() { return account; }
    public Direction getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
}
