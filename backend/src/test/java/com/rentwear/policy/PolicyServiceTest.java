package com.rentwear.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;

class PolicyServiceTest {

    private static RentalPolicy policy(String code) {
        RentalPolicy p = mock();
        given(p.getCode()).willReturn(code);
        return p;
    }

    @Test
    void getAll_hidesInternalSetting() {
        RentalPolicyRepository repository = mock();
        List<RentalPolicy> rows = List.of(policy("MIN_RENTAL_DAYS"), policy("RETURN_REMINDER_DAYS"),
                policy("MAX_COD_ORDERS"));
        given(repository.findAllByOrderBySortOrderAsc()).willReturn(rows);

        assertThat(new PolicyService(repository).getAll()).extracting(PolicyDto::code)
                .containsExactly("MIN_RENTAL_DAYS", "MAX_COD_ORDERS");
    }
}
