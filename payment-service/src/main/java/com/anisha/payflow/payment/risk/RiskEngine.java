package com.anisha.payflow.payment.risk;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Rule-based pre-authorization checks. Pure Java so the rules are easy to
 * test and to explain: currency allow-list, per-transaction limit, daily
 * amount limit and daily velocity (count) limit per customer.
 */
public class RiskEngine {

    public record Limits(BigDecimal maxPerTransaction, BigDecimal maxDailyAmount,
                         int maxDailyCount, Set<String> allowedCurrencies) { }

    public record Decision(boolean approved, List<String> reasons) {
        public String summary() {
            return approved ? "APPROVED" : String.join("; ", reasons);
        }
    }

    private final Limits limits;

    public RiskEngine(Limits limits) {
        this.limits = limits;
    }

    public Decision evaluate(BigDecimal amount, String currency,
                             BigDecimal spentTodayByCustomer, long paymentsTodayByCustomer) {
        List<String> reasons = new ArrayList<>();
        if (!limits.allowedCurrencies().contains(currency)) {
            reasons.add("CURRENCY_NOT_SUPPORTED: " + currency);
        }
        if (amount.compareTo(limits.maxPerTransaction()) > 0) {
            reasons.add("PER_TRANSACTION_LIMIT_EXCEEDED: max " + limits.maxPerTransaction());
        }
        if (spentTodayByCustomer.add(amount).compareTo(limits.maxDailyAmount()) > 0) {
            reasons.add("DAILY_AMOUNT_LIMIT_EXCEEDED: max " + limits.maxDailyAmount());
        }
        if (paymentsTodayByCustomer + 1 > limits.maxDailyCount()) {
            reasons.add("DAILY_VELOCITY_LIMIT_EXCEEDED: max " + limits.maxDailyCount() + " payments");
        }
        return new Decision(reasons.isEmpty(), List.copyOf(reasons));
    }
}
