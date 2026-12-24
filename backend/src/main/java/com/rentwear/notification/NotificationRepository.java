package com.rentwear.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(Long userId);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);

    /** Người này đã được báo sự kiện đó rồi thì bỏ qua. Trả số dòng đã thêm (0 hoặc 1). */
    @Modifying
    @Query(value = """
            INSERT INTO notifications (user_id, kind, title, body, link, dedupe_key, created_at)
            VALUES (:userId, :kind, :title, :body, :link, :dedupeKey, :now)
            ON CONFLICT DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("kind") String kind, @Param("title") String title,
            @Param("body") String body, @Param("link") String link, @Param("dedupeKey") String dedupeKey,
            @Param("now") Instant now);

    /** Người nhận thông báo cho nhân viên: mọi STAFF, ADMIN đang hoạt động. */
    @Query("select u.id from User u where u.role in (com.rentwear.user.Role.STAFF, com.rentwear.user.Role.ADMIN) "
            + "and u.status = com.rentwear.user.UserStatus.ACTIVE order by u.id")
    List<Long> findStaffIds();
}
