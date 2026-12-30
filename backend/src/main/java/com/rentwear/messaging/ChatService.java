package com.rentwear.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.messaging.dto.ChatMessageDto;
import com.rentwear.messaging.dto.ChatProductResponse;
import com.rentwear.messaging.dto.ChatRow;
import com.rentwear.messaging.dto.ChatThread;
import com.rentwear.messaging.model.ChatConversation;
import com.rentwear.messaging.model.ChatMessage;
import com.rentwear.messaging.model.ChatMessageType;
import com.rentwear.messaging.repo.ChatConversationRepository;
import com.rentwear.messaging.repo.ChatMessageRepository;
import com.rentwear.product.Product;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Chat khách – cửa hàng (contract Bonus 1). Mỗi khách một hội thoại, tạo khi khách gửi tin đầu tiên. Đã đọc tính theo
 * phía (khách / cửa hàng). Vai trò do SecurityConfig kiểm: /api/me/chat chỉ khách, /api/staff/chats là STAFF, ADMIN.
 */
@Service
@RequiredArgsConstructor
public class ChatService {
    static final String STORE_NAME = "RentWear";
    static final int PAGE_SIZE = 30;
    static final int MAX_NEW = 100;
    static final int MAX_PER_MINUTE = 20;
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatInboxQuery inboxQuery;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final OrderMapper orderMapper;
    private final Clock clock;

    // ---------- Khách ----------

    @Transactional(readOnly = true)
    public ChatThread customerThread(Long customerId, Long afterId, Long beforeId) {
        requireOneCursor(afterId, beforeId);
        return conversationRepository.findByCustomer_Id(customerId)
                .map(c -> thread(c, false, afterId, beforeId))
                .orElseGet(() -> new ChatThread(null, customerId, user(customerId).getFullName(), 0, false, List.of()));
    }

    @Transactional
    public ChatMessageDto sendAsCustomer(Long customerId, String content, Long productId) {
        User customer = user(customerId);
        Product product = productId == null ? null : productRepository.findById(productId)
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
        ChatConversation conversation = lockOrCreate(customerId);
        // Đếm sau khi khóa: gửi nhiều tin cùng lúc cũng không vượt được
        Instant minuteAgo = Instant.now(clock).minus(Duration.ofMinutes(1));
        if (messageRepository.countByConversation_IdAndFromStoreFalseAndCreatedAtAfter(conversation.getId(), minuteAgo)
                >= MAX_PER_MINUTE) {
            throw ApiException.tooManyRequests("TOO_MANY_REQUESTS", "Bạn gửi tin quá nhanh", 60);
        }
        return append(conversation, customer, false, content, product);
    }

    /** Khách chưa có hội thoại thì không có gì để đánh dấu, không phải lỗi. */
    @Transactional
    public void readByCustomer(Long customerId, long lastMessageId) {
        Optional<ChatConversation> conversation = conversationRepository.findByCustomer_Id(customerId);
        if (conversation.isPresent()) {
            Long id = conversation.get().getId();
            requireMessage(id, lastMessageId);
            conversationRepository.markReadByCustomer(id, lastMessageId);
        }
    }

    @Transactional(readOnly = true)
    public long unreadForCustomer(Long customerId) {
        return messageRepository.countUnreadForCustomer(customerId);
    }

    // ---------- Cửa hàng ----------

    @Transactional(readOnly = true)
    public PageResponse<ChatRow> list(String q, boolean unreadOnly, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        if (q != null && q.trim().length() > MAX_Q) {
            throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
        }
        return PageResponse.of(inboxQuery.search(q, unreadOnly, PageRequest.of(page - 1, limit)));
    }

    @Transactional(readOnly = true)
    public ChatThread storeThread(Long conversationId, Long afterId, Long beforeId) {
        requireOneCursor(afterId, beforeId);
        return thread(conversationRepository.findWithCustomerById(conversationId)
                .orElseThrow(ChatService::conversationNotFound), true, afterId, beforeId);
    }

    @Transactional
    public ChatMessageDto sendAsStore(Long staffId, Long conversationId, String content) {
        User staff = user(staffId);
        ChatConversation conversation = conversationRepository.findWithLockById(conversationId)
                .orElseThrow(ChatService::conversationNotFound);
        return append(conversation, staff, true, content, null);
    }

    @Transactional
    public void readByStore(Long conversationId, long lastMessageId) {
        requireMessage(conversationId, lastMessageId);
        conversationRepository.markReadByStore(conversationId, lastMessageId);
    }

    @Transactional(readOnly = true)
    public long unreadForStore() {
        return conversationRepository.countUnreadForStore();
    }

    // ---------- Dùng chung ----------

    private ChatConversation lockOrCreate(Long customerId) {
        return conversationRepository.findWithLockByCustomer_Id(customerId).orElseGet(() -> {
            conversationRepository.insertIfAbsent(customerId, Instant.now(clock));
            return conversationRepository.findWithLockByCustomer_Id(customerId).orElseThrow();
        });
    }

    /** conversation phải đang bị khóa: id tin tăng đúng thứ tự commit, hỏi afterId mới không bỏ sót tin. */
    private ChatMessageDto append(ChatConversation conversation, User sender, boolean fromStore, String content,
            Product product) {
        Instant now = Instant.now(clock);
        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setFromStore(fromStore);
        message.setContent(content);
        message.setType(product == null ? ChatMessageType.TEXT : ChatMessageType.PRODUCT);
        message.setProduct(product);
        message.setCreatedAt(now);
        message = messageRepository.save(message);
        conversation.setUpdatedAt(now);
        return toDtos(List.of(message), fromStore).getFirst();
    }

    private ChatThread thread(ChatConversation c, boolean storeView, Long afterId, Long beforeId) {
        List<ChatMessage> messages;
        boolean hasOlder = false;
        if (afterId != null) {
            messages = messageRepository.findByConversation_IdAndIdGreaterThanOrderByIdAsc(c.getId(), afterId,
                    Limit.of(MAX_NEW));
        } else {
            // Lấy dư một tin để biết còn tin cũ hơn không
            List<ChatMessage> newestFirst = messageRepository.findByConversation_IdAndIdLessThanOrderByIdDesc(c.getId(),
                    beforeId == null ? Long.MAX_VALUE : beforeId, Limit.of(PAGE_SIZE + 1));
            hasOlder = newestFirst.size() > PAGE_SIZE;
            messages = newestFirst.stream().limit(PAGE_SIZE).toList().reversed();
        }
        return new ChatThread(c.getId(), c.getCustomer().getId(), c.getCustomer().getFullName(),
                storeView ? c.getCustomerLastReadId() : c.getStoreLastReadId(), hasOlder, toDtos(messages, storeView));
    }

    private List<ChatMessageDto> toDtos(List<ChatMessage> messages, boolean storeView) {
        Map<Long, String> thumbnails = orderMapper.thumbnails(messages.stream()
                .filter(m -> m.getProduct() != null).map(m -> m.getProduct().getId()).distinct().toList());
        return messages.stream().map(m -> {
            Product p = m.getProduct();
            return new ChatMessageDto(m.getId(), m.isFromStore(),
                    m.isFromStore() && !storeView ? STORE_NAME : m.getSender().getFullName(), m.getContent(),
                    m.getType(), p == null ? null : ChatProductResponse.of(p, thumbnails.get(p.getId())),
                    m.getCreatedAt());
        }).toList();
    }

    private User user(Long id) {
        return userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
    }

    private void requireMessage(Long conversationId, long messageId) {
        if (!messageRepository.existsByIdAndConversation_Id(messageId, conversationId)) {
            throw ApiException.notFound("Không tìm thấy tin nhắn");
        }
    }

    private static void requireOneCursor(Long afterId, Long beforeId) {
        if (afterId != null && beforeId != null) {
            throw ApiException.badRequest("Chỉ gửi afterId hoặc beforeId");
        }
    }

    private static ApiException conversationNotFound() {
        return ApiException.notFound("Không tìm thấy hội thoại");
    }
}
