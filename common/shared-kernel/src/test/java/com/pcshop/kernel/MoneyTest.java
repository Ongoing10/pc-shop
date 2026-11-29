package com.pcshop.kernel;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void equalityIgnoresScale() {
        assertThat(Money.of(new BigDecimal("100.00"))).isEqualTo(Money.of(100));
        assertThat(Money.of(new BigDecimal("100.00")).hashCode()).isEqualTo(Money.of(100).hashCode());
    }

    @Test
    void rejectsNegativeAndNull() {
        assertThatThrownBy(() -> Money.of(-1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Money.of((BigDecimal) null)).isInstanceOf(DomainException.class);
    }

    @Test
    void subtractionStopsAtZero() {
        assertThat(Money.of(200).minusFloorZero(Money.of(300))).isEqualTo(Money.ZERO);
        assertThat(Money.of(500).minusFloorZero(Money.of(300))).isEqualTo(Money.of(200));
    }

    @Test
    void percentRoundsToWholeDong() {
        assertThat(Money.of(1234567).percent(BigDecimal.TEN)).isEqualTo(Money.of(123457));
    }
}
