package com.rentwear.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserRepository.TokenState;
import com.rentwear.user.UserStatus;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * Thu hồi token theo users.token_version (contract Iter3 3.9). Mỗi request có token đều hỏi isCurrent, nên giữ kết quả
 * trong bộ nhớ 10 giây; bump() xóa ngay phần của user đó.
 */
// ponytail: cache theo từng tiến trình và không tự dọn user cũ (mỗi user vài chục byte). Chạy nhiều máy thì máy khác
// biết trễ tối đa 10 giây; cần nhanh hơn thì chuyển sang cache dùng chung
@Service
@RequiredArgsConstructor
public class TokenVersionService {
    static final Duration TTL = Duration.ofSeconds(10);

    private final UserRepository userRepository;
    private final EntityManager em;
    private final Clock clock;
    private final Map<Long, Snapshot> cache = new ConcurrentHashMap<>();

    private record Snapshot(boolean active, int version, Instant expiresAt) {
    }

    /** User còn tồn tại, ACTIVE và token mang đúng token_version hiện tại. */
    public boolean isCurrent(Long userId, int version) {
        Snapshot s = cache.get(userId);
        // Lệch version thì đọc lại DB rồi mới từ chối: token mới cấp sau khi đổi mật khẩu không bị 401 oan vì cache cũ
        if (s == null || !clock.instant().isBefore(s.expiresAt()) || s.version() != version) {
            s = load(userId);
        }
        return s != null && s.active() && s.version() == version;
    }

    private Snapshot load(Long userId) {
        Instant expiresAt = clock.instant().plus(TTL);
        TokenState state = userRepository.findTokenStateById(userId).orElse(null);
        if (state == null) {
            cache.remove(userId);
            return null;
        }
        Snapshot s = new Snapshot(state.getStatus() == UserStatus.ACTIVE, state.getTokenVersion(), expiresAt);
        cache.put(userId, s);
        return s;
    }

    /**
     * Tăng token_version: mọi token đang có của user hết hiệu lực. Gọi trong transaction của người gọi khi đổi/đặt lại
     * mật khẩu, đăng xuất mọi thiết bị, khóa, đổi role, cấp mật khẩu tạm.
     * Thay đổi đang chờ được ghi xuống trước, rồi User được đọc lại, nên createToken(user) sau đó mang version mới.
     */
    @Transactional
    public void bump(Long userId) {
        userRepository.incrementTokenVersion(userId);
        User user = em.find(User.class, userId);
        if (user != null) {
            em.refresh(user);
        }
        // Xóa sau khi commit: xóa sớm hơn thì request khác có thể nạp lại số cũ vào cache
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.remove(userId);
            }
        });
    }
}
