package com.rentwear.messaging;

import java.time.Instant;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.rentwear.messaging.model.ChatConversation;
import com.rentwear.messaging.model.ChatMessage;
import com.rentwear.messaging.repo.ChatConversationRepository;
import com.rentwear.messaging.repo.ChatMessageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.messaging.dto.ChatConversationResponse;
import com.rentwear.messaging.dto.ChatConversationSummaryResponse;
import com.rentwear.messaging.dto.ChatProductResponse;
import com.rentwear.messaging.dto.ChatRequest;
import com.rentwear.messaging.dto.ChatResponse;
import com.rentwear.messaging.dto.StartChatRequest;
import com.rentwear.messaging.model.ChatMessageType;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMedia;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductMediaType;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductStatus;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductMediaRepository productMediaRepository;
    private final MediaUrls mediaUrls;

    @Transactional(readOnly = true)
    public List<ChatConversationSummaryResponse> list(Long userId) {
        User user = requireChatUser(userId);
        List<ChatConversation> conversations = switch (user.getRole()) {
            case CUSTOMER -> conversationRepository.findByCustomer_IdOrderByUpdatedAtDescIdDesc(userId);
            case STAFF -> conversationRepository.findAllByOrderByUpdatedAtDescIdDesc();
            default -> throw forbidden();
        };
        return conversations.stream().map(conversation -> toSummary(conversation, userId)).toList();
    }

    @Transactional
    public ChatConversationResponse start(Long userId, StartChatRequest request) {
        User customer = requireRole(userId, Role.CUSTOMER);
        activeStoreStaff();

        Product product = request.productId() == null ? null : productRepository.findById(request.productId())
                .filter(item -> item.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));

        ChatConversation conversation = conversationRepository.findByCustomer_Id(userId).orElse(null);

        if (conversation == null) {
            Instant now = Instant.now();
            conversation = new ChatConversation();
            conversation.setCustomer(customer);
            conversation.setCreatedAt(now);
            conversation.setUpdatedAt(now);
            conversation = conversationRepository.save(conversation);
        }
        if (product != null) {
            Instant now = Instant.now();
            ChatMessage latest = messageRepository
                    .findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversation.getId())
                    .orElse(null);
            boolean alreadyLinked = latest != null
                    && latest.getType() == ChatMessageType.PRODUCT
                    && latest.getProduct() != null
                    && Objects.equals(latest.getProduct().getId(), product.getId());
            if (alreadyLinked) {
                return toConversation(conversation, userId);
            }
            ChatMessage productMessage = new ChatMessage();
            productMessage.setConversation(conversation);
            productMessage.setSender(customer);
            productMessage.setContent("Mình muốn hỏi về sản phẩm này.");
            productMessage.setType(ChatMessageType.PRODUCT);
            productMessage.setProduct(product);
            productMessage.setCreatedAt(now);
            messageRepository.save(productMessage);
            conversation.setUpdatedAt(now);
        }
        return toConversation(conversation, userId);
    }

    @Transactional
    public ChatConversationResponse get(Long userId, Long conversationId) {
        ChatConversation conversation = requireParticipant(userId, conversationId);
        List<ChatMessage> messages = messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversationId);
        Instant readAt = Instant.now();
        for (ChatMessage message : messages) {
            if (!Objects.equals(message.getSender().getId(), userId) && message.getReadAt() == null) {
                message.setReadAt(readAt);
            }
        }
        messageRepository.saveAll(messages);
        return toConversation(conversation, userId, messages);
    }

    @Transactional
    public ChatResponse send(Long userId, Long conversationId, ChatRequest request) {
        User sender = requireChatUser(userId);
        ChatConversation conversation = requireParticipant(userId, conversationId);
        Instant now = Instant.now();
        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent(request.content().trim());
        message.setType(ChatMessageType.TEXT);
        message.setCreatedAt(now);
        message = messageRepository.save(message);
        conversation.setUpdatedAt(now);
        return toMessage(message, userId);
    }

    private ChatConversationSummaryResponse toSummary(ChatConversation conversation, Long viewerId) {
        ChatMessage latest = messageRepository
                .findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversation.getId()).orElse(null);
        User other = otherUser(conversation, viewerId);
        Product product = latest != null && latest.getType() == ChatMessageType.PRODUCT
                ? latest.getProduct()
                : null;
        return new ChatConversationSummaryResponse(
                conversation.getId(),
                other.getId(),
                other.getFullName(),
                product == null ? null : product.getId(),
                product == null ? null : product.getName(),
                product == null ? null : product.getSlug(),
                latest == null ? null : latest.getContent(),
                latest == null ? conversation.getUpdatedAt() : latest.getCreatedAt(),
                messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(
                        conversation.getId(), viewerId));
    }

    private ChatConversationResponse toConversation(ChatConversation conversation, Long viewerId) {
        return toConversation(conversation, viewerId,
                messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(conversation.getId()));
    }

    private ChatConversationResponse toConversation(
            ChatConversation conversation, Long viewerId, List<ChatMessage> messages) {
        User other = otherUser(conversation, viewerId);
        Map<Long, ChatProductResponse> productCards = messages.stream()
                .map(ChatMessage::getProduct)
                .filter(Objects::nonNull)
                .distinct()
                .map(this::toChatProduct)
                .collect(Collectors.toMap(ChatProductResponse::id, Function.identity()));
        return new ChatConversationResponse(
                conversation.getId(),
                other.getId(),
                other.getFullName(),
                messages.stream().map(message -> toMessage(message, viewerId, productCards)).toList());
    }

    private String productThumbnailUrl(Product product) {
        if (product == null) {
            return null;
        }
        List<ProductMedia> images = productMediaRepository
                .findByProductIdAndTypeOrderBySortOrderAscIdAsc(product.getId(), ProductMediaType.IMAGE);
        ProductMedia thumbnail = images.stream()
                .filter(media -> Boolean.TRUE.equals(media.getPrimary()))
                .findFirst()
                .orElseGet(() -> images.stream().findFirst().orElse(null));
        return thumbnail == null ? null : mediaUrls.toPublic(thumbnail.getUrl());
    }

    private ChatResponse toMessage(ChatMessage message, Long viewerId) {
        return toMessage(message, viewerId, message.getProduct() == null
                ? Map.of()
                : Map.of(message.getProduct().getId(), toChatProduct(message.getProduct())));
    }

    private ChatResponse toMessage(
            ChatMessage message, Long viewerId, Map<Long, ChatProductResponse> productCards) {
        Product product = message.getProduct();
        return new ChatResponse(
                message.getId(),
                message.getSender().getId(),
                message.getSender().getFullName(),
                message.getContent(),
                message.getType(),
                product == null ? null : productCards.get(product.getId()),
                Objects.equals(message.getSender().getId(), viewerId),
                message.getCreatedAt(),
                message.getReadAt());
    }

    private ChatProductResponse toChatProduct(Product product) {
        return new ChatProductResponse(
                product.getId(),
                product.getName(),
                product.getSlug(),
                productThumbnailUrl(product),
                product.getPricePerDay());
    }

    private User otherUser(ChatConversation conversation, Long viewerId) {
        if (Objects.equals(conversation.getCustomer().getId(), viewerId)) {
            return activeStoreStaff();
        }
        return conversation.getCustomer();
    }

    private ChatConversation requireParticipant(Long userId, Long conversationId) {
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hội thoại"));
        User viewer = requireChatUser(userId);
        boolean isCustomerParticipant = Objects.equals(conversation.getCustomer().getId(), userId);
        boolean isStoreStaff = viewer.getRole() == Role.STAFF || viewer.getRole() == Role.ADMIN;
        if (!isCustomerParticipant && !isStoreStaff) {
            throw ApiException.notFound("Không tìm thấy hội thoại");
        }
        return conversation;
    }

    private User requireChatUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        if (user.getRole() != Role.CUSTOMER && user.getRole() != Role.STAFF) {
            throw forbidden();
        }
        return user;
    }

    private User requireRole(Long userId, Role role) {
        User user = requireChatUser(userId);
        if (user.getRole() != role) {
            throw forbidden();
        }
        return user;
    }

    private User activeStoreStaff() {
        return userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORE_UNAVAILABLE",
                        "Cửa hàng hiện chưa sẵn sàng nhận tin nhắn"));
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "CHAT_FORBIDDEN", "Bạn không có quyền sử dụng tin nhắn");
    }
}
