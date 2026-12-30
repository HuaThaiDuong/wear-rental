package com.rentwear.job;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.ApiException;
import com.rentwear.job.dto.JobRunDto;
import com.rentwear.job.dto.JobStatusDto;

import lombok.RequiredArgsConstructor;

/** Job định kỳ (contract Iter3 5.5). Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/jobs")
@RequiredArgsConstructor
public class JobsController {
    private static final int MAX_LIMIT = 100;

    private final JobRunner jobRunner;

    public record RunResult(String job, int affected, JobRun.Status status, String message) {
    }

    @GetMapping
    public List<JobStatusDto> status() {
        return jobRunner.status();
    }

    @GetMapping("/{job}/runs")
    public List<JobRunDto> runs(@PathVariable String job, @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        return jobRunner.runs(job, limit);
    }

    @PostMapping("/{job}/run")
    public RunResult run(@PathVariable String job) {
        JobRunDto r = jobRunner.run(job);
        return new RunResult(job, r.affected(), r.status(), r.message());
    }
}
