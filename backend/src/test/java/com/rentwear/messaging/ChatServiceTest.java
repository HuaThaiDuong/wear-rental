package com.rentwear.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.rentwear.messaging.model.ChatConversation;
import com.rentwear.messaging.model.ChatMessage;
import com.rentwear.messaging.repo.ChatConversationRepository;
import com.rentwear.messaging.repo.ChatMessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.rentwear.common.ApiException;
import com.rentwear.messaging.dto.ChatConversationResponse;
import com.rentwear.messaging.dto.ChatProductResponse;
import com.rentwear.messaging.dto.ChatResponse;
import com.rentwear.messaging.model.ChatMessageType;
import com.rentwear.messaging.dto.ChatRequest;
import com.rentwear.messaging.dto.StartChatRequest;
import com.rentwear.common.MediaUrls;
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

class ChatServiceTest {
    private final ChatConversationRepository conversationRepository = mock();
    private final ChatMessageRepository messageRepository = mock();
    private final UserRepository userRepository = mock();
    private final ProductRepository productRepository = mock();
    private final ProductMediaRepository productMediaRepository = mock();
    private final ChatService service = new ChatService(
            conversationRepository, messageRepository, userRepository, productRepository,
            productMediaRepository, new MediaUrls("http://localhost:8080"));

    @Test
    void start_staffCannotStartCustomerConversation() {
        User staff = user(2L, Role.STAFF);
        given(userRepository.findById(2L)).willReturn(Optional.of(staff));

        assertThatThrownBy(() -> service.start(2L, new StartChatRequest(null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN)
                .hasFieldOrPropertyWithValue("code", "CHAT_FORBIDDEN");

        verify(conversationRepository, never()).save(any());
    }

    @Test
    void start_customerIsConnectedToTheSingleActiveStoreStaff() {
        User customer = user(1L, Role.CUSTOMER);
        User staff = user(2L, Role.STAFF);
        given(userRepository.findById(1L)).willReturn(Optional.of(customer));
        given(userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE))
                .willReturn(Optional.of(staff));
        given(conversationRepository.findByCustomer_Id(1L)).willReturn(Optional.empty());
        given(conversationRepository.save(any(ChatConversation.class)))
                .willAnswer(invocation -> invocation.getArgument(0));
        given(messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(any()))
                .willReturn(List.of());

        ChatConversationResponse result = service.start(1L, new StartChatRequest(null));

        assertThat(result.otherUserId()).isEqualTo(2L);
        assertThat(result.otherUserName()).isEqualTo("Cửa hàng");
        verify(conversationRepository).save(any(ChatConversation.class));
    }

    @Test
    void start_productContextReusesSingleStoreConversationAndReturnsProductCardData() {
        User customer = user(1L, Role.CUSTOMER);
        User staff = user(2L, Role.STAFF);
        ChatConversation conversation = conversation(1L, 2L);
        Product product = new Product();
        product.setId(44L);
        product.setSlug("dam-dai");
        product.setName("Đầm dài");
        product.setPricePerDay(250_000L);
        product.setStatus(ProductStatus.ACTIVE);
        ProductMedia thumbnail = new ProductMedia();
        thumbnail.setType(ProductMediaType.IMAGE);
        thumbnail.setPrimary(true);
        thumbnail.setUrl("/images/dam-dai.webp");
        given(userRepository.findById(1L)).willReturn(Optional.of(customer));
        given(userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE))
                .willReturn(Optional.of(staff));
        given(productRepository.findById(44L)).willReturn(Optional.of(product));
        given(conversationRepository.findByCustomer_Id(1L)).willReturn(Optional.of(conversation));
        given(productMediaRepository.findByProductIdAndTypeOrderBySortOrderAscIdAsc(
                44L, ProductMediaType.IMAGE)).willReturn(List.of(thumbnail));
        List<ChatMessage> savedMessages = new ArrayList<>();
        given(messageRepository.save(any(ChatMessage.class))).willAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(50L);
            savedMessages.add(message);
            return message;
        });
        given(messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(10L))
                .willAnswer(invocation -> List.copyOf(savedMessages));

        ChatConversationResponse result = service.start(1L, new StartChatRequest(44L));

        assertThat(result.id()).isEqualTo(10L);
        assertThat(result.messages()).hasSize(1);
        assertThat(result.messages().get(0).type()).isEqualTo(ChatMessageType.PRODUCT);
        assertThat(result.messages().get(0).product()).isEqualTo(
                new ChatProductResponse(44L, "Đầm dài", "dam-dai", "http://localhost:8080/images/dam-dai.webp", 250_000L));
        assertThat(result.messages().get(0).content()).isEqualTo("Mình muốn hỏi về sản phẩm này.");
        assertThat(result.messages().get(0).mine()).isTrue();
        verify(conversationRepository, never()).save(any());
    }

    @Test
    void start_withoutAnActiveStaffReturnsStoreUnavailable() {
        User customer = user(1L, Role.CUSTOMER);
        given(userRepository.findById(1L)).willReturn(Optional.of(customer));
        given(userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> service.start(1L, new StartChatRequest(null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.SERVICE_UNAVAILABLE)
                .hasFieldOrPropertyWithValue("code", "STORE_UNAVAILABLE");
    }

    @Test
    void start_repeatedProductContextDoesNotCreateDuplicateCard() {
        User customer = user(1L, Role.CUSTOMER);
        User staff = user(2L, Role.STAFF);
        ChatConversation conversation = conversation(1L, 2L);
        Product product = new Product();
        product.setId(44L);
        product.setStatus(ProductStatus.ACTIVE);
        ChatMessage latest = new ChatMessage();
        latest.setConversation(conversation);
        latest.setSender(customer);
        latest.setType(ChatMessageType.PRODUCT);
        latest.setProduct(product);
        latest.setCreatedAt(Instant.now());

        given(userRepository.findById(1L)).willReturn(Optional.of(customer));
        given(userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE))
                .willReturn(Optional.of(staff));
        given(productRepository.findById(44L)).willReturn(Optional.of(product));
        given(conversationRepository.findByCustomer_Id(1L)).willReturn(Optional.of(conversation));
        given(messageRepository.findFirstByConversation_IdOrderByCreatedAtDescIdDesc(10L))
                .willReturn(Optional.of(latest));
        given(messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(10L))
                .willReturn(List.of(latest));

        ChatConversationResponse result = service.start(1L, new StartChatRequest(44L));

        assertThat(result.messages()).hasSize(1);
        verify(messageRepository, never()).save(any(ChatMessage.class));
    }

    @Test
    void get_nonParticipantCannotReadConversation() {
        ChatConversation conversation = conversation(1L, 2L);
        given(conversationRepository.findById(10L)).willReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.get(99L, 10L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);

        verify(messageRepository, never()).findByConversation_IdOrderByCreatedAtAscIdAsc(10L);
    }

    @Test
    void get_marksIncomingMessagesAsRead() {
        ChatConversation conversation = conversation(1L, 2L);
        given(userRepository.findById(1L)).willReturn(Optional.of(user(1L, Role.CUSTOMER)));
        given(userRepository.findFirstByRoleAndStatusOrderByFullNameAsc(Role.STAFF, UserStatus.ACTIVE))
                .willReturn(Optional.of(user(2L, Role.STAFF)));
        ChatMessage incoming = new ChatMessage();
        incoming.setConversation(conversation);
        incoming.setSender(user(2L, Role.STAFF));
        incoming.setContent("Còn size M");
        incoming.setCreatedAt(Instant.now());
        given(conversationRepository.findById(10L)).willReturn(Optional.of(conversation));
        given(messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(10L))
                .willReturn(List.of(incoming));

        ChatConversationResponse result = service.get(1L, 10L);

        assertThat(result.messages()).hasSize(1);
        assertThat(result.messages().get(0).readAt()).isNotNull();
        assertThat(result.messages().get(0).mine()).isFalse();
        verify(messageRepository).saveAll(List.of(incoming));
    }

    @Test
    void send_participantStoresTrimmedMessage() {
        User customer = user(1L, Role.CUSTOMER);
        ChatConversation conversation = conversation(1L, 2L);
        given(userRepository.findById(1L)).willReturn(Optional.of(customer));
        given(conversationRepository.findById(10L)).willReturn(Optional.of(conversation));
        given(messageRepository.save(any(ChatMessage.class))).willAnswer(invocation -> invocation.getArgument(0));

        ChatResponse result = service.send(1L, 10L, new ChatRequest("  Cho mình hỏi giá thuê  "));

        assertThat(result.content()).isEqualTo("Cho mình hỏi giá thuê");
        assertThat(result.type()).isEqualTo(ChatMessageType.TEXT);
        assertThat(result.mine()).isTrue();
        assertThat(conversation.getUpdatedAt()).isNotNull();
        verify(messageRepository).save(any(ChatMessage.class));
    }

    private static ChatConversation conversation(Long customerId, Long staffId) {
        ChatConversation conversation = new ChatConversation();
        conversation.setId(10L);
        conversation.setCustomer(user(customerId, Role.CUSTOMER));
        conversation.setCreatedAt(Instant.now());
        conversation.setUpdatedAt(Instant.now());
        return conversation;
    }

    private static User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setFullName(role == Role.CUSTOMER ? "Khách hàng" : "Cửa hàng");
        return user;
    }
}
