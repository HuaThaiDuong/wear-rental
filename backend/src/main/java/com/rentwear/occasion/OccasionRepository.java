package com.rentwear.occasion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OccasionRepository extends JpaRepository<Occasion, Long> {

    List<Occasion> findAllByOrderBySortOrderAscIdAsc();

    Optional<Occasion> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
