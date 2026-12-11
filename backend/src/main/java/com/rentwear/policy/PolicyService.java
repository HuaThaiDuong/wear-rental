package com.rentwear.policy;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PolicyService {

    private final RentalPolicyRepository rentalPolicyRepository;

    @Transactional(readOnly = true)
    public List<PolicyDto> getAll() {
        return rentalPolicyRepository.findAllByOrderBySortOrderAsc().stream()
                .map(PolicyDto::from)
                .toList();
    }
}
