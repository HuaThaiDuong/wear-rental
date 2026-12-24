package com.rentwear.notification.dto;

import java.util.List;

import com.rentwear.common.PageResponse;

/** PageResponse thêm unreadCount: mọi thông báo chưa đọc, không riêng trang này. */
public record NotificationPage(List<NotificationDto> items, int page, int limit, long totalItems, int totalPages,
        long unreadCount) {

    public static NotificationPage of(PageResponse<NotificationDto> p, long unreadCount) {
        return new NotificationPage(p.items(), p.page(), p.limit(), p.totalItems(), p.totalPages(), unreadCount);
    }
}
