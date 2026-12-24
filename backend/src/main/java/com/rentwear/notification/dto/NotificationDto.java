package com.rentwear.notification.dto;

import java.time.Instant;

import com.rentwear.notification.Notification;
import com.rentwear.notification.NotificationKind;

/** Contract Iter4 4.3. link: đường dẫn trong web. */
public record NotificationDto(Long id, NotificationKind kind, String title, String body, String link, boolean read,
        Instant createdAt) {

    public static NotificationDto from(Notification n) {
        return new NotificationDto(n.getId(), n.getKind(), n.getTitle(), n.getBody(), n.getLink(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
