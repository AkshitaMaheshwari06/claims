package com.chubb.claims.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Money")
class MoneyTest {

    @Test
    @DisplayName("normalises to two decimal places")
    void normalisesScale() {
        assertThat(Money.of("100", "AUD").amount()).isEqualByComparingTo("100.00");
        assertThat(Money.of("100.005", "AUD").amount()).isEqualByComparingTo("100.01");
    }

    @Test
    @DisplayName("refuses a negative amount")
    void refusesNegative() {
        // A negative reserve is not a small liability, it is a bug that would net off against
        // real exposure on the manager dashboard.
        assertThatThrownBy(() -> Money.of("-1.00", "AUD"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("negative");
    }

    @Test
    @DisplayName("adds and subtracts within one currency")
    void addsAndSubtracts() {
        assertThat(Money.of("100.00", "AUD").plus(Money.of("50.50", "AUD")))
                .isEqualTo(Money.of("150.50", "AUD"));
        assertThat(Money.of("100.00", "AUD").minus(Money.of("50.50", "AUD")))
                .isEqualTo(Money.of("49.50", "AUD"));
    }

    @Test
    @DisplayName("refuses to mix currencies")
    void refusesCurrencyMixing() {
        // Six APAC markets - a silent AUD + SGD addition would be undetectable in a total.
        assertThatThrownBy(() -> Money.of("100.00", "AUD").plus(Money.of("100.00", "SGD")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("currency mismatch");
    }

    @Test
    @DisplayName("subtraction below zero is an error, not a negative balance")
    void refusesSubtractionBelowZero() {
        assertThatThrownBy(() -> Money.of("10.00", "AUD").minus(Money.of("20.00", "AUD")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"0.00,false", "0.01,true", "9999.99,true"})
    @DisplayName("knows whether it is a positive amount")
    void detectsPositive(String amount, boolean expected) {
        assertThat(Money.of(amount, "AUD").isPositive()).isEqualTo(expected);
    }

    @Test
    @DisplayName("compares amounts within one currency")
    void comparesAmounts() {
        assertThat(Money.of("100.00", "AUD").isGreaterThan(Money.of("99.99", "AUD"))).isTrue();
        assertThat(Money.of("100.00", "AUD").isGreaterThan(Money.of("100.00", "AUD"))).isFalse();
    }

    @Test
    @DisplayName("zero is currency-aware")
    void zeroCarriesCurrency() {
        Money zero = Money.zero(Currency.getInstance("SGD"));

        assertThat(zero.amount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(zero.currency().getCurrencyCode()).isEqualTo("SGD");
    }

    @Test
    @DisplayName("prints as currency code and amount")
    void printsReadably() {
        assertThat(Money.of("1234.50", "AUD")).hasToString("AUD 1234.50");
    }

    @Test
    @DisplayName("rejects null inputs")
    void rejectsNulls() {
        assertThatThrownBy(() -> new Money(null, Currency.getInstance("AUD")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Money(BigDecimal.ONE, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Money.of("1.00", "AUD").plus(null))
                .isInstanceOf(NullPointerException.class);
    }
}
