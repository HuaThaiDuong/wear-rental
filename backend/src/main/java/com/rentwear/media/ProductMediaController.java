package com.rentwear.media;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.media.dto.MediaDto;
import com.rentwear.media.dto.UpdateMediaRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/products/{id}/media")
@RequiredArgsConstructor
public class ProductMediaController {
    private final ProductMediaService service;

    @GetMapping
    public List<MediaDto> get(@PathVariable Long id) {
        return service.get(id);
    }

    @PutMapping
    public List<MediaDto> replace(@PathVariable Long id, @Valid @RequestBody UpdateMediaRequest req) {
        return service.replace(id, req.media());
    }
}
