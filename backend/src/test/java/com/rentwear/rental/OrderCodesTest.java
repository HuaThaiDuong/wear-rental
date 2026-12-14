package com.rentwear.rental;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrderCodesTest {

    @Test
    void format_padsToSixDigits() {
        assertThat(OrderCodes.format(123L)).isEqualTo("RW000123");
        assertThat(OrderCodes.format(1L)).isEqualTo("RW000001");
        assertThat(OrderCodes.format(1234567L)).isEqualTo("RW1234567");
    }

    @Test
    void parse_acceptsCodeWithOrWithoutPrefix() {
        assertThat(OrderCodes.parse("RW000123")).contains(123L);
        assertThat(OrderCodes.parse("rw123")).contains(123L);
        assertThat(OrderCodes.parse("123")).contains(123L);
        assertThat(OrderCodes.parse("  Rw000123 ")).contains(123L);
        assertThat(OrderCodes.parse(OrderCodes.format(987654L))).contains(987654L);
    }

    @Test
    void parse_rejectsOtherText() {
        assertThat(OrderCodes.parse(null)).isEmpty();
        assertThat(OrderCodes.parse("")).isEmpty();
        assertThat(OrderCodes.parse("RW")).isEmpty();
        assertThat(OrderCodes.parse("RW12a")).isEmpty();
        assertThat(OrderCodes.parse("Nguyễn Văn A")).isEmpty();
        assertThat(OrderCodes.parse("0912345678x")).isEmpty();
        assertThat(OrderCodes.parse("RW000000")).isEmpty();
        assertThat(OrderCodes.parse("99999999999999999999")).isEmpty(); // tràn Long
    }
}
