package com.rentwear.sizechart;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.sizechart.dto.SizeChartDto;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/categories/{slug}/size-chart")
@RequiredArgsConstructor
public class SizeChartController {
    private final SizeChartService service;

    @GetMapping
    public SizeChartDto get(@PathVariable String slug) {
        return service.get(slug);
    }
}
