package com.rentwear.policy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PolicyService {

    private final RentalPolicyRepository rentalPolicyRepository;

    // Cài đặt nội bộ của cửa hàng, không phải chính sách cho khách
    private static final Set<String> INTERNAL = Set.of("RETURN_REMINDER_DAYS",
            "FITTING_SLOT_CAPACITY", "FITTING_WINDOW_DAYS");

    /** API public /api/policies. */
    @Transactional(readOnly = true)
    public List<PolicyDto> getAll() {
        return rentalPolicyRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(p -> !INTERNAL.contains(p.getCode()))
                .map(PolicyDto::from)
                .toList();
    }
}
