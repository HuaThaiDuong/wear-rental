package com.rentwear.messaging;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.messaging.dto.ChatConversationResponse;
import com.rentwear.messaging.dto.ChatConversationSummaryResponse;
import com.rentwear.messaging.dto.ChatRequest;
import com.rentwear.messaging.dto.ChatResponse;
import com.rentwear.messaging.dto.StartChatRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    @GetMapping
    public List<ChatConversationSummaryResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return chatService.list(userId(jwt));
    }

    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatConversationResponse start(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartChatRequest request) {
        return chatService.start(userId(jwt), request);
    }

    @GetMapping("/conversations/{id}")
    public ChatConversationResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return chatService.get(userId(jwt), id);
    }

    @PostMapping("/conversations/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatResponse send(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody ChatRequest request) {
        return chatService.send(userId(jwt), id, request);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
