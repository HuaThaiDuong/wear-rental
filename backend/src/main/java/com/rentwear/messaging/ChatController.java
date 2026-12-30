package com.rentwear.messaging;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.messaging.dto.ChatMessageDto;
import com.rentwear.messaging.dto.ChatRequest;
import com.rentwear.messaging.dto.ChatThread;
import com.rentwear.messaging.dto.ReadRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Hội thoại của khách đang đăng nhập (contract Bonus 1.2). Chỉ CUSTOMER, do luật /api/me/chat/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    public record UnreadCount(long count) {
    }

    @GetMapping
    public ChatThread thread(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long afterId,
            @RequestParam(required = false) Long beforeId) {
        return chatService.customerThread(userId(jwt), afterId, beforeId);
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChatRequest request) {
        return chatService.sendAsCustomer(userId(jwt), request.content(), request.productId());
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReadRequest request) {
        chatService.readByCustomer(userId(jwt), request.lastMessageId());
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(chatService.unreadForCustomer(userId(jwt)));
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
