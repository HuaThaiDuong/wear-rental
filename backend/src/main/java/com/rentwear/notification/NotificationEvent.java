package com.rentwear.notification;

/** Phát qua AppNotifier. refId: xem NotificationKind. */
public record NotificationEvent(NotificationKind kind, Long refId) {
}
