package com.rentwear.report;

import java.io.IOException;
import java.time.LocalDate;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.report.ReportService.Report;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** Báo cáo Excel (contract Iter4 5.3). Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
public class ReportController {
    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ReportService service;
    // Mỗi lúc một báo cáo, người sau chờ: app đã dùng khoảng 400/512MB của Render, vài báo cáo lớn cùng lúc là hết RAM
    private final Lock oneAtATime = new ReentrantLock();

    /** Ghi thẳng ra response, không giữ cả file trong bộ nhớ. Mọi lỗi 400 xảy ra trước dòng ghi đầu tiên. */
    @GetMapping("/export")
    public void export(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to, HttpServletResponse response) throws IOException {
        oneAtATime.lock();
        try {
            Report report = service.load(from, to, Long.valueOf(jwt.getSubject()));
            response.setContentType(XLSX);
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                    .filename("bao-cao-" + from + "-den-" + to + ".xlsx").build().toString());
            ReportWorkbook.write(report, response.getOutputStream());
        } finally {
            oneAtATime.unlock();
        }
    }
}
