package com.rentwear.rental.event;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/** Ghi lịch sử đơn (contract Iter3 3.13). */
@Service
@RequiredArgsConstructor
public class OrderEventService {
    // order_events.message VARCHAR(500)
    private static final int MAX_MESSAGE = 500;

    private final OrderEventRepository orderEventRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    /** 4800000 → "4.800.000đ", để ghép vào message. */
    public static String vnd(long amount) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,dđ", amount);
    }

    /**
     * Ghi trong transaction đang mở của người gọi (không có thì ném lỗi): đơn không đổi thì lịch sử cũng không có.
     * actorId = null: hệ thống, khách hoặc VNPay (khách thì message ghi "Khách ...").
     * message dài quá 500 ký tự (thường do ghép ghi chú vào cuối) thì cắt bớt.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void log(Long orderId, OrderEventType type, String message, Long actorId) {
        OrderEvent e = new OrderEvent();
        e.setOrderId(orderId);
        e.setType(type);
        e.setMessage(cut(message));
        e.setActor(actorId == null ? null : userRepository.getReferenceById(actorId));
        e.setCreatedAt(Instant.now(clock));
        orderEventRepository.save(e);
    }

    /** Cắt còn 500 ký tự; job_runs.message cũng dài tối đa 500. */
    public static String cut(String message) {
        if (message.length() <= MAX_MESSAGE) {
            return message;
        }
        // Không cắt đôi một emoji
        int end = Character.isHighSurrogate(message.charAt(MAX_MESSAGE - 1)) ? MAX_MESSAGE - 1 : MAX_MESSAGE;
        return message.substring(0, end);
    }
}
