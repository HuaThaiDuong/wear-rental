package com.rentwear.customer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.rentwear.customer.dto.CustomerFlags;

class CustomerRiskTest {

    @ParameterizedTest
    @CsvSource({
            // không tới, trả trễ, hư/mất, đang quá hạn
            "0, 0, 0, false, LOW",
            "1, 0, 0, false, MEDIUM",
            "0, 1, 0, false, MEDIUM",
            "0, 0, 1, false, MEDIUM",
            "1, 1, 1, false, MEDIUM",
            "0, 9, 0, false, MEDIUM",
            "2, 0, 0, false, HIGH",
            "0, 0, 2, false, HIGH",
            "0, 0, 0, true, HIGH"})
    void of(int noShow, int late, int damage, boolean overdue, CustomerRisk expected) {
        assertThat(CustomerRisk.of(new CustomerFlags(noShow, late, damage, overdue))).isEqualTo(expected);
    }
}
