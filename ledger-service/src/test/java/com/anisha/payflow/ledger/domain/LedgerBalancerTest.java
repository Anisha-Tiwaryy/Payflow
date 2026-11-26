package com.anisha.payflow.ledger.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LedgerBalancerTest {

    @Test
    void captureDebitsClearingAndCreditsMerchant() {
        List<LedgerBalancer.Line> lines = LedgerBalancer.linesFor(TransactionType.CAPTURE, new BigDecimal("500.00"));
        assertThat(lines).containsExactly(
                new LedgerBalancer.Line(Accounts.CASH_CLEARING, Direction.DEBIT, new BigDecimal("500.00")),
                new LedgerBalancer.Line(Accounts.MERCHANT_PAYABLE, Direction.CREDIT, new BigDecimal("500.00")));
        assertThatCode(() -> LedgerBalancer.validate(lines)).doesNotThrowAnyException();
    }

    @Test
    void refundReversesTheCaptureEntries() {
        List<LedgerBalancer.Line> lines = LedgerBalancer.linesFor(TransactionType.REFUND, new BigDecimal("120.00"));
        assertThat(lines.get(0).account()).isEqualTo(Accounts.MERCHANT_PAYABLE);
        assertThat(lines.get(0).direction()).isEqualTo(Direction.DEBIT);
        assertThat(lines.get(1).account()).isEqualTo(Accounts.CASH_CLEARING);
        assertThat(lines.get(1).direction()).isEqualTo(Direction.CREDIT);
    }

    @Test
    void rejectsUnbalancedLines() {
        List<LedgerBalancer.Line> lines = List.of(
                new LedgerBalancer.Line("a", Direction.DEBIT, new BigDecimal("100")),
                new LedgerBalancer.Line("b", Direction.CREDIT, new BigDecimal("99.99")));
        assertThatThrownBy(() -> LedgerBalancer.validate(lines))
                .isInstanceOf(UnbalancedTransactionException.class)
                .hasMessageContaining("do not equal");
    }

    @Test
    void rejectsOneSidedTransaction() {
        List<LedgerBalancer.Line> lines = List.of(new LedgerBalancer.Line("a", Direction.DEBIT, BigDecimal.ONE));
        assertThatThrownBy(() -> LedgerBalancer.validate(lines)).isInstanceOf(UnbalancedTransactionException.class);
    }

    @Test
    void rejectsZeroOrNegativeLines() {
        List<LedgerBalancer.Line> lines = List.of(
                new LedgerBalancer.Line("a", Direction.DEBIT, BigDecimal.ZERO),
                new LedgerBalancer.Line("b", Direction.CREDIT, BigDecimal.ZERO));
        assertThatThrownBy(() -> LedgerBalancer.validate(lines)).isInstanceOf(UnbalancedTransactionException.class);
    }
}
