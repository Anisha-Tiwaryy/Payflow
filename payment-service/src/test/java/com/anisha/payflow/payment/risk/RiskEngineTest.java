package com.anisha.payflow.payment.risk;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RiskEngineTest {

    private final RiskEngine engine = new RiskEngine(new RiskEngine.Limits(
            new BigDecimal("200000"), new BigDecimal("500000"), 10, Set.of("INR", "USD")));

    @Test
    void approvesPaymentWithinAllLimits() {
        RiskEngine.Decision d = engine.evaluate(new BigDecimal("5000"), "INR", BigDecimal.ZERO, 0);
        assertThat(d.approved()).isTrue();
        assertThat(d.summary()).isEqualTo("APPROVED");
    }

    @Test
    void declinesUnsupportedCurrency() {
        RiskEngine.Decision d = engine.evaluate(new BigDecimal("50"), "EUR", BigDecimal.ZERO, 0);
        assertThat(d.approved()).isFalse();
        assertThat(d.reasons()).anyMatch(r -> r.startsWith("CURRENCY_NOT_SUPPORTED"));
    }

    @Test
    void perTransactionLimitIsInclusive() {
        assertThat(engine.evaluate(new BigDecimal("200000"), "INR", BigDecimal.ZERO, 0).approved()).isTrue();
        assertThat(engine.evaluate(new BigDecimal("200000.01"), "INR", BigDecimal.ZERO, 0).approved()).isFalse();
    }

    @Test
    void declinesWhenDailyAmountWouldBeExceeded() {
        RiskEngine.Decision d = engine.evaluate(new BigDecimal("1000"), "INR", new BigDecimal("499500"), 3);
        assertThat(d.reasons()).anyMatch(r -> r.startsWith("DAILY_AMOUNT_LIMIT_EXCEEDED"));
    }

    @Test
    void declinesEleventhPaymentOfTheDay() {
        assertThat(engine.evaluate(BigDecimal.TEN, "INR", BigDecimal.ZERO, 9).approved()).isTrue();
        assertThat(engine.evaluate(BigDecimal.TEN, "INR", BigDecimal.ZERO, 10).reasons())
                .anyMatch(r -> r.startsWith("DAILY_VELOCITY_LIMIT_EXCEEDED"));
    }

    @Test
    void reportsEveryBrokenRule() {
        RiskEngine.Decision d = engine.evaluate(new BigDecimal("300000"), "GBP", new BigDecimal("400000"), 10);
        assertThat(d.reasons()).hasSize(4);
    }
}
