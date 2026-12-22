package com.rentwear.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TemporaryPasswordsTest {
    // Regex mật khẩu của RegisterRequest (Iter1)
    private static final String REGISTER = "^(?=.*[A-Za-z])(?=.*\\d)[\\x21-\\x7E]{8,64}$";

    @Test
    void generate_12Chars_upperLowerDigit_noConfusingChars_matchesRegisterRegex() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String p = TemporaryPasswords.generate();
            assertThat(p).hasSize(12).matches(REGISTER).matches(".*[A-Z].*").matches(".*[a-z].*")
                    .matches(".*\\d.*").doesNotContainPattern("[0O1lI]");
            seen.add(p);
        }
        assertThat(seen).hasSize(2000);
    }
}
