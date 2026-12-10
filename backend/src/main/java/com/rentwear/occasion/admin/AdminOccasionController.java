package com.rentwear.occasion.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.occasion.admin.dto.AdminOccasionDto;
import com.rentwear.occasion.admin.dto.OccasionRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/occasions")
@RequiredArgsConstructor
public class AdminOccasionController {
    private final AdminOccasionService service;

    @GetMapping
    public List<AdminOccasionDto> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminOccasionDto create(@Valid @RequestBody OccasionRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public AdminOccasionDto update(@PathVariable Long id, @Valid @RequestBody OccasionRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
