package com.rentwear.messaging;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.messaging.ChatController.UnreadCount;
import com.rentwear.messaging.dto.ChatMessageDto;
import com.rentwear.messaging.dto.ChatRequest;
import com.rentwear.messaging.dto.ChatRow;
import com.rentwear.messaging.dto.ChatThread;
import com.rentwear.messaging.dto.ReadRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Hộp thư cửa hàng (contract Bonus 1.2). STAFF, ADMIN, do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/chats")
@RequiredArgsConstructor
public class StaffChatController {
    private final ChatService chatService;

    @GetMapping
    public PageResponse<ChatRow> list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean unread, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return chatService.list(q, unread, page, limit);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount() {
        return new UnreadCount(chatService.unreadForStore());
    }

    @GetMapping("/{id}")
    public ChatThread thread(@PathVariable Long id, @RequestParam(required = false) Long afterId,
            @RequestParam(required = false) Long beforeId) {
        return chatService.storeThread(id, afterId, beforeId);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ChatRequest request) {
        return chatService.sendAsStore(Long.valueOf(jwt.getSubject()), id, request.content());
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable Long id, @Valid @RequestBody ReadRequest request) {
        chatService.readByStore(id, request.lastMessageId());
    }
}
