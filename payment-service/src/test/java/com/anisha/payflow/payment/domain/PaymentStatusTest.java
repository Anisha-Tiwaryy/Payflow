package com.anisha.payflow.payment.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentStatusTest {

    @Test
    void authorizedCanBeCapturedOrVoided() {
        assertThat(PaymentStatus.AUTHORIZED.allowedNext())
                .containsExactlyInAnyOrder(PaymentStatus.CAPTURED, PaymentStatus.VOIDED);
    }

    @Test
    void capturedCanOnlyMoveToRefundStates() {
        assertThat(PaymentStatus.CAPTURED.canTransitionTo(PaymentStatus.PARTIALLY_REFUNDED)).isTrue();
        assertThat(PaymentStatus.CAPTURED.canTransitionTo(PaymentStatus.REFUNDED)).isTrue();
        assertThat(PaymentStatus.CAPTURED.canTransitionTo(PaymentStatus.VOIDED)).isFalse();
        assertThat(PaymentStatus.CAPTURED.canTransitionTo(PaymentStatus.CAPTURED)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"REFUNDED", "DECLINED", "VOIDED"})
    void terminalStatesAllowNothing(PaymentStatus status) {
        assertThat(status.isTerminal()).isTrue();
        for (PaymentStatus next : PaymentStatus.values()) {
            assertThat(status.canTransitionTo(next)).isFalse();
        }
    }
}
