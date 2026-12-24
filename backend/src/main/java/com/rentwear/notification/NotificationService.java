package com.rentwear.notification;

import java.time.Clock;
import java.time.Instant;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.notification.dto.NotificationDto;
import com.rentwear.notification.dto.NotificationPage;

import lombok.RequiredArgsConstructor;

/** Chuông của người đang đăng nhập (contract Iter4 5.2). Ghi thông báo: NotificationListener. */
@Service
@RequiredArgsConstructor
public class NotificationService {
    static final int MAX_LIMIT = 50;

    private final NotificationRepository repository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public NotificationPage list(Long userId, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        return NotificationPage.of(PageResponse.of(repository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page - 1, limit))
                .map(NotificationDto::from)), unreadCount(userId));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    /** Đã đọc rồi thì giữ nguyên lúc đọc. Của người khác cũng báo như không có. */
    @Transactional
    public void markRead(Long userId, Long id) {
        Notification n = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy thông báo"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now(clock));
        }
    }

    @Transactional
    public void markAllRead(Long userId) {
        repository.markAllRead(userId, Instant.now(clock));
    }
}
