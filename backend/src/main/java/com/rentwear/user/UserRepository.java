package com.rentwear.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    interface TokenState {
        UserStatus getStatus();

        int getTokenVersion();
    }

    /** Hai cột cần để kiểm token mỗi request (TokenVersionService). */
    @Query("select u.status as status, u.tokenVersion as tokenVersion from User u where u.id = :id")
    Optional<TokenState> findTokenStateById(@Param("id") Long id);

    // flush trước: em.refresh(user) ngay sau đó không làm mất thay đổi chưa ghi (mật khẩu mới...)
    @Modifying(flushAutomatically = true)
    @Query("update User u set u.tokenVersion = u.tokenVersion + 1 where u.id = :id")
    int incrementTokenVersion(@Param("id") Long id);
}
