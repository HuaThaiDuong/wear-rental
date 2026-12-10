package com.rentwear.policy;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalPolicyRepository extends JpaRepository<RentalPolicy, String> {

    List<RentalPolicy> findAllByOrderBySortOrderAsc();
}
