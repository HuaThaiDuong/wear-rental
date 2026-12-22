package com.rentwear.job;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    Optional<JobRun> findFirstByJobOrderByStartedAtDescIdDesc(String job);

    List<JobRun> findByJobOrderByStartedAtDescIdDesc(String job, Limit limit);

    /** Job có lần chạy nào từ after tới giờ không, trừ lần chạy kiểu except. */
    boolean existsByJobAndTriggerNotAndStartedAtAfter(String job, JobTrigger except, Instant after);

    @Transactional
    @Modifying
    @Query("delete from JobRun r where r.startedAt < :before")
    int deleteStartedBefore(@Param("before") Instant before);
}
