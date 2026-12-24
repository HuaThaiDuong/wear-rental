package com.rentwear.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.rentwear.common.ApiException;
import com.rentwear.job.dto.JobRunDto;
import com.rentwear.job.dto.JobStatusDto;
import com.rentwear.rental.event.OrderEventService;

/**
 * Chạy các job định kỳ và ghi nhật ký job_runs (contract Iter3 3.7). Ba cách chạy: theo lịch, lazy (API đọc gọi
 * runIfStale vì Render Free ngủ thì lịch không chạy) và admin bấm. Job tự khóa đơn nên chạy chồng vẫn đúng.
 */
@Service
public class JobRunner {
    static final String PRUNE_JOB_RUNS = "PRUNE_JOB_RUNS";
    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    private static final long INITIAL_DELAY_MS = 60_000;
    private static final long PERIOD_MS = 300_000;
    private static final Duration PERIOD = Duration.ofMillis(PERIOD_MS);
    private static final Duration KEEP_RUNS = Duration.ofDays(7);

    private final JobRunRepository jobRunRepository;
    private final Clock clock;
    // Mã job → việc, theo thứ tự chạy. PRUNE_JOB_RUNS phải đứng cuối (xem isStale)
    private final Map<String, IntSupplier> jobs = new LinkedHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Instant nextRunAt;

    public JobRunner(OrderJobs orderJobs, NotificationJobs notificationJobs, JobRunRepository jobRunRepository,
            Clock clock) {
        this.jobRunRepository = jobRunRepository;
        this.clock = clock;
        this.nextRunAt = Instant.now(clock).plusMillis(INITIAL_DELAY_MS);
        jobs.put("EXPIRE_PENDING", orderJobs::expirePending);
        jobs.put("MARK_OVERDUE", orderJobs::markOverdue);
        jobs.put("COD_NO_SHOW", orderJobs::cancelUnpaidNoShows);
        jobs.put("PAID_NO_SHOW", orderJobs::cancelPaidNoShows);
        jobs.put("RETURN_REMINDER", notificationJobs::remindReturns);
        jobs.put("SEND_EMAILS", notificationJobs::sendEmails);
        jobs.put("PRUNE_OLD_DATA", notificationJobs::pruneOldData);
        jobs.put(PRUNE_JOB_RUNS, () -> jobRunRepository.deleteStartedBefore(Instant.now(clock).minus(KEEP_RUNS)));
    }

    // Chờ 60 giây sau khi khởi động: máy Render yếu, lúc app đang lên không chạy thêm việc
    @Scheduled(initialDelay = INITIAL_DELAY_MS, fixedDelay = PERIOD_MS)
    void everyFiveMinutes() {
        try {
            runAll(JobTrigger.SCHEDULE);
        } finally {
            nextRunAt = Instant.now(clock).plus(PERIOD);
        }
    }

    /** Vừa sang ngày mới: đơn quá hạn, không tới nhận được xử lý ngay. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    void nightly() {
        runAll(JobTrigger.SCHEDULE);
    }

    /** Chạy lần lượt mọi job; job lỗi thì ghi ERROR rồi chạy tiếp job sau. Đang có lần chạy khác thì bỏ qua. */
    public void runAll(JobTrigger trigger) {
        exclusively(() -> jobs.keySet().forEach(job -> execute(job, trigger)));
    }

    /**
     * Chạy cả nhóm nếu lần chạy gần nhất đã quá 5 phút. API đọc gọi ở đầu, trước khi mở transaction (mỗi lô job mở
     * transaction riêng). Đang có lần chạy khác thì bỏ qua, không chờ. Không bao giờ ném lỗi: job hỏng thì API vẫn chạy.
     */
    public void runIfStale() {
        try {
            // Xét bên trong exclusively: request thứ hai không chạy lại nhóm mà request đầu vừa chạy xong
            exclusively(() -> {
                if (isStale()) {
                    jobs.keySet().forEach(job -> execute(job, JobTrigger.LAZY));
                }
            });
        } catch (RuntimeException e) {
            log.error("Lazy job run failed", e);
        }
    }

    /** Admin chạy một job ngay (trigger MANUAL). */
    public JobRunDto run(String job) {
        return JobRunDto.from(execute(requireKnown(job), JobTrigger.MANUAL));
    }

    /** Mỗi job một dòng, theo thứ tự chạy, kèm lần chạy gần nhất (null nếu chưa chạy lần nào). */
    public List<JobStatusDto> status() {
        return jobs.keySet().stream()
                .map(job -> JobStatusDto.from(job,
                        jobRunRepository.findFirstByJobOrderByStartedAtDescIdDesc(job).orElse(null), nextRunAt))
                .toList();
    }

    public List<JobRunDto> runs(String job, int limit) {
        return jobRunRepository.findByJobOrderByStartedAtDescIdDesc(requireKnown(job), Limit.of(limit)).stream()
                .map(JobRunDto::from).toList();
    }

    // Xét job cuối nhóm: nó có dòng nghĩa là lần đó đã chạy hết nhóm. Bấm tay một job không tính là chạy cả nhóm
    private boolean isStale() {
        return !jobRunRepository.existsByJobAndTriggerNotAndStartedAtAfter(PRUNE_JOB_RUNS, JobTrigger.MANUAL,
                Instant.now(clock).minus(PERIOD));
    }

    private void exclusively(Runnable task) {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            task.run();
        } finally {
            running.set(false);
        }
    }

    private JobRun execute(String job, JobTrigger trigger) {
        JobRun run = new JobRun();
        run.setJob(job);
        run.setTrigger(trigger);
        run.setStartedAt(Instant.now(clock));
        try {
            run.setAffected(jobs.get(job).getAsInt());
            run.setStatus(JobRun.Status.OK);
        } catch (RuntimeException e) {
            log.error("Job {} failed", job, e);
            run.setStatus(JobRun.Status.ERROR);
            run.setMessage(OrderEventService.cut(e.getMessage() == null ? e.toString() : e.getMessage()));
        }
        run.setFinishedAt(Instant.now(clock));
        return jobRunRepository.save(run);
    }

    private String requireKnown(String job) {
        if (!jobs.containsKey(job)) {
            throw ApiException.notFound("Không có job " + job);
        }
        return job;
    }
}
