package com.rentwear.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentwear.user.User;

import jakarta.persistence.LockModeType;

/** Truy vấn riêng của trang Tài khoản; không sửa UserRepository (của Dương). */
interface AccountRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findWithLockById(Long id);

    /**
     * Đếm admin ACTIVE và khóa các dòng đó (theo id, cùng một thứ tự cho mọi request). Hai admin cùng hạ/khóa nhau
     * thì request sau chờ request trước xong rồi mới đếm, nên không thể cùng lúc mất cả hai.
     */
    @Query(value = "SELECT count(*) FROM (SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'"
            + " ORDER BY id FOR UPDATE) a", nativeQuery = true)
    long lockAndCountActiveAdmins();

    @Query("select count(o) from RentalOrder o where o.userId = :userId")
    long countOrders(@Param("userId") Long userId);

    boolean existsByEmail(String email);
}
