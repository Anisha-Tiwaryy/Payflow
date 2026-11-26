package com.anisha.payflow.payment.config;

import com.anisha.payflow.payment.risk.RiskEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Set;

@Configuration
public class PaymentConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public RiskEngine riskEngine(
            @Value("${payflow.risk.max-per-transaction}") BigDecimal maxPerTransaction,
            @Value("${payflow.risk.max-daily-amount}") BigDecimal maxDailyAmount,
            @Value("${payflow.risk.max-daily-count}") int maxDailyCount,
            @Value("${payflow.risk.allowed-currencies}") Set<String> allowedCurrencies) {
        return new RiskEngine(new RiskEngine.Limits(maxPerTransaction, maxDailyAmount, maxDailyCount, allowedCurrencies));
    }
}
