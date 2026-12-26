package com.rentwear.messaging.repo;

import java.util.List;
import java.util.Optional;

import com.rentwear.messaging.model.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByConversation_IdOrderByCreatedAtAscIdAsc(Long conversationId);

    Optional<ChatMessage> findFirstByConversation_IdOrderByCreatedAtDescIdDesc(Long conversationId);

    long countByConversation_IdAndSender_IdNotAndReadAtIsNull(Long conversationId, Long viewerId);
}
