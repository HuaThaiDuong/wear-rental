package com.rentwear.fitting;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface FittingAppointmentRepository extends JpaRepository<FittingAppointment, Long>,
        JpaSpecificationExecutor<FittingAppointment> {

    /** Lịch sắp tới: BOOKED và khung chưa kết thúc. :hour là giờ VN hiện tại, khung bắt đầu từ giờ đó chưa kết thúc. */
    String UPCOMING = "(f.status = com.rentwear.fitting.FittingStatus.BOOKED "
            + "and (f.fitDate > :today or (f.fitDate = :today and f.slotHour >= :hour)))";

    interface SlotCount {
        int getHour();

        long getTotal();
    }

    /** Giữ khóa key tới hết transaction (contract Iter4 9.4). count(*): hàm trả void, Hibernate không đọc được. */
    @Query(value = "SELECT count(*) FROM pg_advisory_xact_lock(CAST(hashtextextended(:key, 0) AS bigint))",
            nativeQuery = true)
    long lock(@Param("key") String key);

    long countByFitDateAndSlotHourAndStatusNot(LocalDate date, int hour, FittingStatus status);

    @Query("select f.slotHour as hour, count(f) as total from FittingAppointment f "
            + "where f.fitDate = :date and f.status <> com.rentwear.fitting.FittingStatus.CANCELLED group by f.slotHour")
    List<SlotCount> countSlots(@Param("date") LocalDate date);

    @Query("select f from FittingAppointment f where f.user.id = :userId and " + UPCOMING)
    List<FittingAppointment> findUpcoming(@Param("userId") Long userId, @Param("today") LocalDate today,
            @Param("hour") int hour);

    /** Lịch sắp tới trước (gần nhất trước), rồi lịch cũ mới nhất trước. */
    @EntityGraph(attributePaths = "store")
    @Query(value = "select f from FittingAppointment f where f.user.id = :userId order by "
            + "case when " + UPCOMING + " then 0 else 1 end, "
            + "case when " + UPCOMING + " then f.fitDate end asc, "
            + "case when " + UPCOMING + " then f.slotHour end asc, "
            + "f.fitDate desc, f.slotHour desc, f.id desc",
            countQuery = "select count(f) from FittingAppointment f where f.user.id = :userId")
    Page<FittingAppointment> findMine(@Param("userId") Long userId, @Param("today") LocalDate today,
            @Param("hour") int hour, Pageable pageable);

    @Query("select i from FittingItem i join fetch i.product where i.appointment.id in :ids order by i.id")
    List<FittingItem> findItems(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FittingAppointment> findWithLockById(Long id);

    @Override
    @EntityGraph(attributePaths = {"user", "store", "handledBy"})
    Page<FittingAppointment> findAll(Specification<FittingAppointment> spec, Pageable pageable);
}
