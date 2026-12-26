package com.rentwear.job.dto;

import java.time.Instant;

import com.rentwear.job.JobRun;
import com.rentwear.job.JobTrigger;

/** Một lần chạy job (contract Iter3 5.5). */
public record JobRunDto(
        Long id,
        JobTrigger trigger,
        Instant startedAt,
        Instant finishedAt,
        int affected,
        JobRun.Status status,
        String message) {

    public static JobRunDto from(JobRun r) {
        return new JobRunDto(r.getId(), r.getTrigger(), r.getStartedAt(), r.getFinishedAt(), r.getAffected(),
                r.getStatus(), r.getMessage());
    }
}
