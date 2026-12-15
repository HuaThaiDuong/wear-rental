package com.rentwear.media;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.media.dto.SignatureRequest;
import com.rentwear.media.dto.SignatureResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/media")
@RequiredArgsConstructor
public class MediaController {
    private final ProductMediaService service;

    @PostMapping("/signature")
    public SignatureResponse sign(@Valid @RequestBody SignatureRequest req) {
        return service.sign(req);
    }
}
