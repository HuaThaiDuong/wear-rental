package com.rentwear.rental.event;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/** Ghi lịch sử đơn (contract Iter3 3.13). */
@Service
@RequiredArgsConstructor
public class OrderEventService {

    private final OrderEventRepository orderEventRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    /**
     * Ghi trong transaction đang mở của người gọi (không có thì ném lỗi): đơn không đổi thì lịch sử cũng không có.
     * actorId = null: hệ thống, khách hoặc VNPay (khách thì message ghi "Khách ...").
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void log(Long orderId, OrderEventType type, String message, Long actorId) {
        OrderEvent e = new OrderEvent();
        e.setOrderId(orderId);
        e.setType(type);
        e.setMessage(message);
        e.setActor(actorId == null ? null : userRepository.getReferenceById(actorId));
        e.setCreatedAt(Instant.now(clock));
        orderEventRepository.save(e);
    }
}
