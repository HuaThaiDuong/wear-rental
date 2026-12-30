package com.rentwear.job;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Một lần chạy một job định kỳ (bảng job_runs, V21). */
@Entity
@Table(name = "job_runs")
@Getter
@Setter
public class JobRun {
    public enum Status {
        OK,
        ERROR
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Mã job, vd MARK_OVERDUE
    @Column(nullable = false, length = 40)
    private String job;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private JobTrigger trigger;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    // Số đơn (dòng) bị ảnh hưởng
    @Column(nullable = false)
    private int affected;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status;

    @Column(length = 500)
    private String message;
}
