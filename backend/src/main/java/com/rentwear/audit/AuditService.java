package com.rentwear.audit;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.rentwear.security.ClientIp;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Ghi nhật ký thao tác (contract Iter4 3.13), cùng transaction với người gọi: thao tác hỏng thì không có dòng nào.
 * KHÔNG BAO GIỜ đưa mật khẩu, token, mật khẩu tạm vào targetLabel hay detail.
 */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ClientIp clientIp;
    private final Clock clock;

    /** Người làm lấy từ token của request. targetId, detail có thể null. */
    @Transactional
    public void log(AuditAction action, AuditTarget targetType, Long targetId, String targetLabel, String detail) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Jwt jwt = auth != null && auth.getPrincipal() instanceof Jwt j ? j : null;
        logAs(jwt == null ? null : Long.valueOf(jwt.getSubject()), jwt == null ? null : jwt.getClaimAsString("email"),
                action, targetType, targetId, targetLabel, detail);
    }

    /** Khi chưa có SecurityContext (đăng nhập): truyền người làm vào, cả hai có thể null. */
    @Transactional
    public void logAs(Long actorId, String actorEmail, AuditAction action, AuditTarget targetType, Long targetId,
            String targetLabel, String detail) {
        AuditLog a = new AuditLog();
        a.setActor(actorId == null ? null : userRepository.getReferenceById(actorId));
        a.setActorEmail(cut(actorEmail, 255));
        a.setAction(action);
        a.setTargetType(targetType);
        a.setTargetId(targetId);
        a.setTargetLabel(cut(targetLabel, 200));
        a.setDetail(cut(detail, 1000));
        a.setIp(cut(currentIp(), 45));
        a.setCreatedAt(Instant.now(clock));
        auditLogRepository.save(a);
    }

    /** null khi không chạy trong một request (job). */
    private String currentIp() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes r
                ? clientIp.of(r.getRequest()) : null;
    }

    private static String cut(String s, int max) {
        if (s == null || s.length() <= max) {
            return s;
        }
        // Không cắt đôi một emoji
        return s.substring(0, Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max);
    }
}
