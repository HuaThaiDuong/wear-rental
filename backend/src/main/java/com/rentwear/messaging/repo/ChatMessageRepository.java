package com.rentwear.messaging.repo;

import java.time.Instant;
import java.util.List;

import com.rentwear.messaging.model.ChatMessage;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @EntityGraph(attributePaths = {"sender", "product"})
    List<ChatMessage> findByConversation_IdAndIdLessThanOrderByIdDesc(Long conversationId, long beforeId, Limit limit);

    @EntityGraph(attributePaths = {"sender", "product"})
    List<ChatMessage> findByConversation_IdAndIdGreaterThanOrderByIdAsc(Long conversationId, long afterId, Limit limit);

    boolean existsByIdAndConversation_Id(Long id, Long conversationId);

    /** Số tin khách gửi từ lúc since. */
    long countByConversation_IdAndFromStoreFalseAndCreatedAtAfter(Long conversationId, Instant since);

    /** Số tin cửa hàng gửi mà khách chưa đọc. */
    @Query("select count(m) from ChatMessage m join m.conversation c "
            + "where c.customer.id = :customerId and m.id > c.customerLastReadId and m.fromStore = true")
    long countUnreadForCustomer(@Param("customerId") Long customerId);
}
