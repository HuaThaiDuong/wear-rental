package com.rentwear.job.dto;

import java.time.Instant;

import com.rentwear.job.JobRun;
import com.rentwear.job.JobTrigger;

/** Một job và lần chạy gần nhất (contract Iter3 5.5). Chưa chạy lần nào thì các field last* null. */
public record JobStatusDto(
        String job,
        Instant lastRunAt,
        JobTrigger lastTrigger,
        JobRun.Status lastStatus,
        Integer lastAffected,
        String lastMessage,
        Instant nextRunAt) {

    public static JobStatusDto from(String job, JobRun last, Instant nextRunAt) {
        return last == null ? new JobStatusDto(job, null, null, null, null, null, nextRunAt)
                : new JobStatusDto(job, last.getStartedAt(), last.getTrigger(), last.getStatus(), last.getAffected(),
                        last.getMessage(), nextRunAt);
    }
}
