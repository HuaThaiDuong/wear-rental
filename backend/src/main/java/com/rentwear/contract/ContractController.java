package com.rentwear.contract;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.contract.ContractService.Contract;

import lombok.RequiredArgsConstructor;

/** Tải hợp đồng PDF (contract Iter4 5.4). Quyền do luật /api/me/orders/**, /api/staff/** trong SecurityConfig. */
@RestController
@RequiredArgsConstructor
public class ContractController {
    private final ContractService service;

    @GetMapping("/api/me/orders/{id}/contract")
    public ResponseEntity<byte[]> mine(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return pdf(service.forCustomer(Long.valueOf(jwt.getSubject()), id));
    }

    @GetMapping("/api/staff/orders/{id}/contract")
    public ResponseEntity<byte[]> staff(@PathVariable Long id) {
        return pdf(service.forStaff(id));
    }

    private static ResponseEntity<byte[]> pdf(Contract contract) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("hop-dong-" + contract.code() + ".pdf").build().toString())
                .body(ContractPdf.render(contract));
    }
}
