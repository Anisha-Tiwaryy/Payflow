package com.anisha.payflow.ledger.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Double-entry rules: every transaction posts at least one debit and one
 * credit, every line is positive, and total debits equal total credits.
 */
public final class LedgerBalancer {

    public record Line(String account, Direction direction, BigDecimal amount) { }

    private LedgerBalancer() { }

    /** Builds the two balanced lines for a payment event. */
    public static List<Line> linesFor(TransactionType type, BigDecimal amount) {
        return switch (type) {
            case CAPTURE -> List.of(
                    new Line(Accounts.CASH_CLEARING, Direction.DEBIT, amount),
                    new Line(Accounts.MERCHANT_PAYABLE, Direction.CREDIT, amount));
            case REFUND -> List.of(
                    new Line(Accounts.MERCHANT_PAYABLE, Direction.DEBIT, amount),
                    new Line(Accounts.CASH_CLEARING, Direction.CREDIT, amount));
        };
    }

    public static void validate(List<Line> lines) {
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        boolean hasDebit = false;
        boolean hasCredit = false;
        for (Line line : lines) {
            if (line.amount() == null || line.amount().signum() <= 0) {
                throw new UnbalancedTransactionException("Ledger line amounts must be positive");
            }
            if (line.direction() == Direction.DEBIT) {
                debits = debits.add(line.amount());
                hasDebit = true;
            } else {
                credits = credits.add(line.amount());
                hasCredit = true;
            }
        }
        if (!hasDebit || !hasCredit) {
            throw new UnbalancedTransactionException("A transaction needs at least one debit and one credit");
        }
        if (debits.compareTo(credits) != 0) {
            throw new UnbalancedTransactionException("Debits " + debits + " do not equal credits " + credits);
        }
    }
}
