package com.rentwear.occasion;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/occasions")
@RequiredArgsConstructor
public class OccasionController {

    private final OccasionService occasionService;

    @GetMapping
    public List<OccasionDto> getAll() {
        return occasionService.getAll();
    }
}
