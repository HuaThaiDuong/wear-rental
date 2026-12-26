package com.rentwear.messaging.repo;

import java.util.List;
import java.util.Optional;

import com.rentwear.messaging.model.ChatConversation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {
    List<ChatConversation> findByCustomer_IdOrderByUpdatedAtDescIdDesc(Long customerId);

    List<ChatConversation> findAllByOrderByUpdatedAtDescIdDesc();

    Optional<ChatConversation> findByCustomer_Id(Long customerId);
}
