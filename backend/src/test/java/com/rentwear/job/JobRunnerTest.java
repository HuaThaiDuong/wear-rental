package com.rentwear.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import com.rentwear.config.TimeConfig;
import com.rentwear.job.dto.JobStatusDto;

class JobRunnerTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final String[] ALL =
            {"EXPIRE_PENDING", "MARK_OVERDUE", "COD_NO_SHOW", "PAID_NO_SHOW",
                    "RETURN_REMINDER", "SEND_EMAILS", "PRUNE_OLD_DATA", "PRUNE_JOB_RUNS"};

    private final OrderJobs orderJobs = mock();
    private final NotificationJobs notificationJobs = mock();
    private final JobRunRepository repository = mock();
    private final JobRunner runner = new JobRunner(orderJobs, notificationJobs, repository,
            Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final List<JobRun> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        given(repository.save(any())).willAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    private void lastGroupRunIsFresh(boolean fresh) {
        willReturn(fresh).given(repository).existsByJobAndTriggerNotAndStartedAtAfter("PRUNE_JOB_RUNS",
                JobTrigger.MANUAL, NOW.minusSeconds(300));
    }

    @Test
    void oneJobFails_errorLogged_othersStillRun() {
        given(orderJobs.markOverdue()).willThrow(new IllegalStateException("x".repeat(600)));
        given(orderJobs.cancelPaidNoShows()).willReturn(2);
        given(notificationJobs.remindReturns()).willReturn(3);
        given(notificationJobs.sendEmails()).willReturn(4);
        given(notificationJobs.pruneOldData()).willReturn(5);

        runner.runAll(JobTrigger.SCHEDULE);

        assertThat(saved).extracting(JobRun::getJob).containsExactly(ALL);
        assertThat(saved).allSatisfy(r -> {
            assertThat(r.getTrigger()).isEqualTo(JobTrigger.SCHEDULE);
            assertThat(r.getStartedAt()).isEqualTo(NOW);
            assertThat(r.getFinishedAt()).isEqualTo(NOW);
        });
        assertThat(saved).filteredOn(r -> r.getStatus() == JobRun.Status.ERROR).singleElement().satisfies(r -> {
            assertThat(r.getJob()).isEqualTo("MARK_OVERDUE");
            assertThat(r.getMessage()).hasSize(500);
            assertThat(r.getAffected()).isZero();
        });
        assertThat(saved.subList(3, 7)).extracting(JobRun::getAffected).containsExactly(2, 3, 4, 5);
        verify(repository).deleteStartedBefore(NOW.minusSeconds(7 * 86_400));
    }

    @Test
    void runIfStale_onlyWhenLastGroupRunOlderThan5Minutes() {
        lastGroupRunIsFresh(true);
        runner.runIfStale();
        verifyNoInteractions(orderJobs);

        lastGroupRunIsFresh(false);
        runner.runIfStale();
        assertThat(saved).extracting(JobRun::getJob).containsExactly(ALL);
        assertThat(saved).allSatisfy(r -> assertThat(r.getTrigger()).isEqualTo(JobTrigger.LAZY));
    }

    @Test
    void runIfStale_databaseError_neverThrows_andCanRunAgain() {
        given(repository.existsByJobAndTriggerNotAndStartedAtAfter(any(), any(), any()))
                .willThrow(new DataAccessResourceFailureException("db down"));
        assertThatCode(runner::runIfStale).doesNotThrowAnyException();

        lastGroupRunIsFresh(false);
        runner.runIfStale();
        assertThat(saved).hasSize(ALL.length);
    }

    /** Lần chạy khác đang dở: bỏ qua ngay, không chờ. */
    @Test
    void anotherRunInProgress_skipped() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        given(orderJobs.expirePending()).willAnswer(inv -> {
            started.countDown();
            finish.await(5, TimeUnit.SECONDS);
            return 0;
        });
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> runner.runAll(JobTrigger.SCHEDULE));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

        runner.runIfStale();
        verify(repository, never()).existsByJobAndTriggerNotAndStartedAtAfter(any(), any(), any());

        finish.countDown();
        first.get(5, TimeUnit.SECONDS);
        verify(orderJobs, times(1)).expirePending();
        assertThat(saved).hasSize(ALL.length);
    }

    @Test
    void run_manual_oneJobOnly_unknown404() {
        given(orderJobs.cancelUnpaidNoShows()).willReturn(3);

        assertThat(runner.run("COD_NO_SHOW")).satisfies(r -> {
            assertThat(r.affected()).isEqualTo(3);
            assertThat(r.status()).isEqualTo(JobRun.Status.OK);
            assertThat(r.trigger()).isEqualTo(JobTrigger.MANUAL);
        });
        assertThat(saved).hasSize(1);

        assertThatThrownBy(() -> runner.run("NOPE")).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThatThrownBy(() -> runner.runs("NOPE", 20)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThat(saved).hasSize(1);
    }

    @Test
    void status_everyJobInOrder_lastRunOrNull_nextRun() {
        JobRun last = new JobRun();
        last.setStartedAt(NOW.minusSeconds(60));
        last.setTrigger(JobTrigger.LAZY);
        last.setStatus(JobRun.Status.OK);
        last.setAffected(2);
        given(repository.findFirstByJobOrderByStartedAtDescIdDesc(any())).willReturn(Optional.empty());
        given(repository.findFirstByJobOrderByStartedAtDescIdDesc(eq("MARK_OVERDUE"))).willReturn(Optional.of(last));

        List<JobStatusDto> status = runner.status();

        assertThat(status).extracting(JobStatusDto::job).containsExactly(ALL);
        assertThat(status.get(0).lastRunAt()).isNull();
        assertThat(status.get(0).lastAffected()).isNull();
        assertThat(status.get(1)).isEqualTo(new JobStatusDto("MARK_OVERDUE", NOW.minusSeconds(60), JobTrigger.LAZY,
                JobRun.Status.OK, 2, null, NOW.plusSeconds(60)));

        runner.everyFiveMinutes();
        assertThat(runner.status().get(0).nextRunAt()).isEqualTo(NOW.plusSeconds(300));
    }
}
