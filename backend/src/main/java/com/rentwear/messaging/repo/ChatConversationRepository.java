package com.rentwear.messaging.repo;

import java.time.Instant;
import java.util.Optional;

import com.rentwear.messaging.model.ChatConversation;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {
    @EntityGraph(attributePaths = "customer")
    Optional<ChatConversation> findByCustomer_Id(Long customerId);

    @EntityGraph(attributePaths = "customer")
    Optional<ChatConversation> findWithCustomerById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ChatConversation> findWithLockByCustomer_Id(Long customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ChatConversation> findWithLockById(Long id);

    /** Hai tab gửi tin đầu cùng lúc: tab sau chờ tab trước xong rồi bỏ qua, không lỗi trùng customer_id. */
    @Modifying
    @Query(value = "INSERT INTO chat_conversations (customer_id, created_at, updated_at) VALUES (:customerId, :now, :now) "
            + "ON CONFLICT (customer_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("customerId") Long customerId, @Param("now") Instant now);

    // Một câu UPDATE có điều kiện: hai người đọc cùng lúc cũng không lùi
    @Modifying
    @Query("update ChatConversation c set c.customerLastReadId = :messageId "
            + "where c.id = :id and c.customerLastReadId < :messageId")
    int markReadByCustomer(@Param("id") Long id, @Param("messageId") long messageId);

    @Modifying
    @Query("update ChatConversation c set c.storeLastReadId = :messageId "
            + "where c.id = :id and c.storeLastReadId < :messageId")
    int markReadByStore(@Param("id") Long id, @Param("messageId") long messageId);

    /** Số hội thoại có tin khách mà cửa hàng chưa đọc. */
    @Query("select count(c) from ChatConversation c where exists (select 1 from ChatMessage m "
            + "where m.conversation = c and m.id > c.storeLastReadId and m.fromStore = false)")
    long countUnreadForStore();
}
