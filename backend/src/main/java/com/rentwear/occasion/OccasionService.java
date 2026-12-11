package com.rentwear.occasion;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OccasionService {

    private final OccasionRepository occasionRepository;

    @Transactional(readOnly = true)
    public List<OccasionDto> getAll() {
        return occasionRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(OccasionDto::from)
                .toList();
    }
}
