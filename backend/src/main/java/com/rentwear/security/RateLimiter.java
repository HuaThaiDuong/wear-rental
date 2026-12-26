package com.rentwear.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Đếm số lần gọi theo khóa trong một cửa sổ cố định, trong bộ nhớ.
 * shortcut: mỗi máy chủ đếm riêng, chạy từ hai máy trở lên thì chuyển sang bộ đếm dùng chung (Redis).
 */
class RateLimiter {
    static final int MAX_KEYS = 10_000;

    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** 0: được đi tiếp. Lớn hơn 0: số giây phải chờ. */
    long acquire(String key, SecurityProperties.Limit limit) {
        Instant now = clock.instant();
        if (windows.size() >= MAX_KEYS && !windows.containsKey(key)) {
            windows.values().removeIf(w -> !w.endsAt.isAfter(now));
            if (windows.size() >= MAX_KEYS) {
                return 0; // Đầy: không đếm thêm IP mới, thà bỏ sót còn hơn chặn khách thật
            }
        }
        Window window = windows.compute(key, (k, old) -> old == null || !old.endsAt.isAfter(now)
                ? new Window(1, now.plus(limit.window()))
                : new Window(old.count + 1, old.endsAt));
        return window.count <= limit.max() ? 0 : secondsUntil(window.endsAt, now);
    }

    // Làm tròn lên, ít nhất 1. Bỏ phần lẻ dưới mili giây: Postgres làm tròn giờ nên 15 phút có thể dư vài trăm nano giây
    static long secondsUntil(Instant end, Instant now) {
        return Math.max(1, Math.ceilDiv(Duration.between(now, end).toMillis(), 1000));
    }

    private record Window(int count, Instant endsAt) {
    }
}
