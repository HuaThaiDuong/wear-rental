package com.rentwear.security;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginThrottleRepository extends JpaRepository<LoginThrottle, String> {
    /**
     * Thêm một lần sai (contract Iter4 9.4). Một câu duy nhất: hai request cùng lúc không mất lượt đếm.
     * Phải xét "hết cửa sổ hoặc hết khóa" trước, vì locked_until có thể NULL.
     */
    @Query(nativeQuery = true, value = """
            INSERT INTO login_throttles (email, failures, window_started_at) VALUES (:email, 1, :now)
            ON CONFLICT (email) DO UPDATE SET
                failures = CASE WHEN login_throttles.window_started_at < :since OR login_throttles.locked_until <= :now
                                THEN 1 ELSE login_throttles.failures + 1 END,
                window_started_at = CASE WHEN login_throttles.window_started_at < :since OR login_throttles.locked_until <= :now
                                THEN :now ELSE login_throttles.window_started_at END,
                locked_until = CASE WHEN login_throttles.window_started_at < :since OR login_throttles.locked_until <= :now THEN NULL
                                    WHEN login_throttles.failures + 1 >= :maxFailures THEN :until
                                    ELSE login_throttles.locked_until END
            RETURNING *""")
    LoginThrottle addFailure(@Param("email") String email, @Param("now") Instant now, @Param("since") Instant since,
            @Param("until") Instant until, @Param("maxFailures") int maxFailures);

    @Modifying
    @Query("delete from LoginThrottle t where t.email = :email")
    void clear(@Param("email") String email);
}
