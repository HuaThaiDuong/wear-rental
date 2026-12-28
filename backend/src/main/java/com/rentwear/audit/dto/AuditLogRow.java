package com.rentwear.audit.dto;

import java.time.Instant;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditLog;
import com.rentwear.audit.AuditTarget;

/** Một dòng nhật ký (contract Iter4 6.6). actorName theo tài khoản hiện tại, actorEmail chụp lại lúc thao tác. */
public record AuditLogRow(Long id, Instant createdAt, String actorName, String actorEmail, AuditAction action,
        AuditTarget targetType, Long targetId, String targetLabel, String detail, String ip) {

    public static AuditLogRow from(AuditLog a) {
        return new AuditLogRow(a.getId(), a.getCreatedAt(), a.getActor() == null ? null : a.getActor().getFullName(),
                a.getActorEmail(), a.getAction(), a.getTargetType(), a.getTargetId(), a.getTargetLabel(),
                a.getDetail(), a.getIp());
    }
}
