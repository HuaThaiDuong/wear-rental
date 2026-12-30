package com.rentwear.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;

import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.messaging.dto.ChatMessageDto;
import com.rentwear.messaging.dto.ChatThread;
import com.rentwear.messaging.model.ChatConversation;
import com.rentwear.messaging.model.ChatMessage;
import com.rentwear.messaging.model.ChatMessageType;
import com.rentwear.messaging.repo.ChatConversationRepository;
import com.rentwear.messaging.repo.ChatMessageRepository;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMedia;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductMediaType;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

// Chạy trên Postgres: chưa đọc theo phía, hai tab gửi tin đầu cùng lúc ở ChatIntegrationTest; danh sách, tìm kiếm ở
// ListQueriesIntegrationTest
class ChatServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-30T08:00:00Z");
    private static final Long ME = 1L;
    private static final Long STAFF = 2L;
    private static final Long CONVERSATION = 5L;

    private final ChatConversationRepository conversations = mock();
    private final ChatMessageRepository messages = mock();
    private final ChatInboxQuery inbox = mock();
    private final UserRepository users = mock();
    private final ProductRepository products = mock();
    private final ProductMediaRepository media = mock();
    private final User customer = user(ME, Role.CUSTOMER, "Nguyễn Minh Anh");
    private final User staff = user(STAFF, Role.STAFF, "Trần Nhân Viên");
    private final ChatService service = new ChatService(conversations, messages, inbox, users, products,
            new OrderMapper(media, new MediaUrls("http://localhost:8080"), mock(CancellationPolicy.class),
                    mock(OrderExtensionRepository.class), mock(RentalPolicies.class)),
            Clock.fixed(NOW, TimeConfig.VIETNAM));

    @BeforeEach
    void setUp() {
        given(users.findById(ME)).willReturn(Optional.of(customer));
        given(users.findById(STAFF)).willReturn(Optional.of(staff));
        given(messages.save(any())).willAnswer(i -> {
            ChatMessage m = i.getArgument(0);
            m.setId(41L);
            return m;
        });
    }

    private static User user(Long id, Role role, String name) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setFullName(name);
        return u;
    }

    /** Hội thoại 5 của khách 1: khách đã đọc tới tin 7, cửa hàng tới tin 9. */
    private ChatConversation conversation() {
        ChatConversation c = new ChatConversation();
        c.setId(CONVERSATION);
        c.setCustomer(customer);
        c.setCustomerLastReadId(7);
        c.setStoreLastReadId(9);
        given(conversations.findByCustomer_Id(ME)).willReturn(Optional.of(c));
        given(conversations.findWithLockByCustomer_Id(ME)).willReturn(Optional.of(c));
        given(conversations.findWithCustomerById(CONVERSATION)).willReturn(Optional.of(c));
        given(conversations.findWithLockById(CONVERSATION)).willReturn(Optional.of(c));
        return c;
    }

    private ChatMessage message(long id, boolean fromStore) {
        ChatMessage m = new ChatMessage();
        m.setId(id);
        m.setSender(fromStore ? staff : customer);
        m.setFromStore(fromStore);
        m.setContent("Tin " + id);
        m.setCreatedAt(NOW);
        return m;
    }

    private Product product(ProductStatus status) {
        Product p = new Product();
        p.setId(4L);
        p.setSlug("vest-nam");
        p.setName("Vest nam");
        p.setPricePerDay(300_000L);
        p.setStatus(status);
        given(products.findById(4L)).willReturn(Optional.of(p));
        ProductMedia image = new ProductMedia();
        image.setProduct(p);
        image.setUrl("/images/vest.webp");
        given(media.findByProductIdInAndTypeAndPrimaryTrue(List.of(4L), ProductMediaType.IMAGE))
                .willReturn(List.of(image));
        return p;
    }

    private static void assertFails(Runnable call, HttpStatus status, String code, String message) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("status", status)
                .hasFieldOrPropertyWithValue("code", code).hasMessage(message);
    }

    // ---------- Khách mở chat ----------

    @Test
    void open_withoutConversation_isEmptyAndCreatesNothing() {
        ChatThread thread = service.customerThread(ME, null, null);

        assertThat(thread).isEqualTo(new ChatThread(null, ME, "Nguyễn Minh Anh", 0, false, List.of()));
        verify(conversations).findByCustomer_Id(ME);
        verifyNoMoreInteractions(conversations);
        verifyNoInteractions(messages);
    }

    // ---------- Gửi tin ----------

    @Test
    void firstMessage_createsConversation_thenLocksBeforeInsertingMessage() {
        ChatConversation c = conversation();
        given(conversations.findWithLockByCustomer_Id(ME)).willReturn(Optional.empty(), Optional.of(c));

        service.sendAsCustomer(ME, "Còn size M không ạ?", null);

        var steps = inOrder(conversations, messages);
        steps.verify(conversations).findWithLockByCustomer_Id(ME);
        steps.verify(conversations).insertIfAbsent(ME, NOW);
        steps.verify(conversations).findWithLockByCustomer_Id(ME);
        steps.verify(messages).countByConversation_IdAndFromStoreFalseAndCreatedAtAfter(any(), any());
        steps.verify(messages).save(any());
    }

    @Test
    void customerSends_locksExistingConversation_andDoesNotMarkRead() {
        ChatConversation c = conversation();

        ChatMessageDto sent = service.sendAsCustomer(ME, "Còn size M không ạ?", null);

        assertThat(sent).isEqualTo(new ChatMessageDto(41L, false, "Nguyễn Minh Anh", "Còn size M không ạ?",
                ChatMessageType.TEXT, null, NOW));
        var steps = inOrder(conversations, messages);
        steps.verify(conversations).findWithLockByCustomer_Id(ME);
        steps.verify(messages).save(any());
        verify(conversations, never()).insertIfAbsent(any(), any());
        assertThat(c.getUpdatedAt()).isEqualTo(NOW);
        assertThat(c.getCustomerLastReadId()).isEqualTo(7);
        assertThat(c.getStoreLastReadId()).isEqualTo(9);
    }

    @Test
    void customerSends_neverLooksForStaff() {
        conversation();

        service.sendAsCustomer(ME, "Có ai không ạ?", null);

        verify(users).findById(ME);
        verifyNoMoreInteractions(users);
    }

    @Test
    void customerSends_withProduct_returnsCard() {
        conversation();
        product(ProductStatus.ACTIVE);

        ChatMessageDto sent = service.sendAsCustomer(ME, "Còn không ạ?", 4L);

        assertThat(sent.type()).isEqualTo(ChatMessageType.PRODUCT);
        assertThat(sent.product().slug()).isEqualTo("vest-nam");
        assertThat(sent.product().pricePerDay()).isEqualTo(300_000);
        assertThat(sent.product().thumbnailUrl()).isEqualTo("http://localhost:8080/images/vest.webp");
        assertThat(sent.product().available()).isTrue();
    }

    @Test
    void customerSends_hiddenOrMissingProduct_404_andCreatesNothing() {
        product(ProductStatus.HIDDEN);

        assertFails(() -> service.sendAsCustomer(ME, "Còn không ạ?", 4L), HttpStatus.NOT_FOUND, "NOT_FOUND",
                "Không tìm thấy sản phẩm");
        assertFails(() -> service.sendAsCustomer(ME, "Còn không ạ?", 99L), HttpStatus.NOT_FOUND, "NOT_FOUND",
                "Không tìm thấy sản phẩm");
        verifyNoInteractions(conversations, messages);
    }

    @Test
    void customer21stMessageInAMinute_429() {
        conversation();
        given(messages.countByConversation_IdAndFromStoreFalseAndCreatedAtAfter(CONVERSATION, NOW.minusSeconds(60)))
                .willReturn(19L, 20L);

        service.sendAsCustomer(ME, "Tin 20", null);
        assertFails(() -> service.sendAsCustomer(ME, "Tin 21", null), HttpStatus.TOO_MANY_REQUESTS,
                "TOO_MANY_REQUESTS", "Bạn gửi tin quá nhanh, thử lại sau 1 phút");

        verify(messages).save(any());
    }

    @Test
    void staffSends_onBehalfOfStore_noLimit_doesNotMarkRead() {
        ChatConversation c = conversation();

        ChatMessageDto sent = service.sendAsStore(STAFF, CONVERSATION, "Dạ còn ạ");

        // Nhân viên thấy đồng nghiệp nào trả lời
        assertThat(sent.fromStore()).isTrue();
        assertThat(sent.senderName()).isEqualTo("Trần Nhân Viên");
        var steps = inOrder(conversations, messages);
        steps.verify(conversations).findWithLockById(CONVERSATION);
        steps.verify(messages).save(any());
        verify(messages, never()).countByConversation_IdAndFromStoreFalseAndCreatedAtAfter(any(), any());
        assertThat(c.getUpdatedAt()).isEqualTo(NOW);
        assertThat(c.getCustomerLastReadId()).isEqualTo(7);
        assertThat(c.getStoreLastReadId()).isEqualTo(9);
    }

    @Test
    void staff_unknownConversation_404() {
        assertFails(() -> service.sendAsStore(STAFF, 99L, "Dạ"), HttpStatus.NOT_FOUND, "NOT_FOUND",
                "Không tìm thấy hội thoại");
        assertFails(() -> service.storeThread(99L, null, null), HttpStatus.NOT_FOUND, "NOT_FOUND",
                "Không tìm thấy hội thoại");
    }

    // ---------- Đọc tin ----------

    @Test
    void customerNeverSeesStaffName_staffDoes() {
        conversation();
        given(messages.findByConversation_IdAndIdLessThanOrderByIdDesc(any(), anyLong(), any()))
                .willReturn(List.of(message(8, true), message(7, false)));

        ChatThread mine = service.customerThread(ME, null, null);
        ChatThread store = service.storeThread(CONVERSATION, null, null);

        assertThat(mine.messages()).extracting(ChatMessageDto::senderName).containsExactly("Nguyễn Minh Anh", "RentWear");
        assertThat(mine.toString()).doesNotContain("Trần Nhân Viên");
        assertThat(store.messages()).extracting(ChatMessageDto::senderName)
                .containsExactly("Nguyễn Minh Anh", "Trần Nhân Viên");
        // Phía bên kia đã đọc tới đâu
        assertThat(mine.otherLastReadId()).isEqualTo(9);
        assertThat(store.otherLastReadId()).isEqualTo(7);
    }

    @Test
    void latestPage_30OldestFirst_hasOlder() {
        conversation();
        given(messages.findByConversation_IdAndIdLessThanOrderByIdDesc(CONVERSATION, Long.MAX_VALUE, Limit.of(31)))
                .willReturn(LongStream.iterate(131, id -> id - 1).limit(31).mapToObj(id -> message(id, false)).toList());

        ChatThread thread = service.customerThread(ME, null, null);

        assertThat(thread.hasOlder()).isTrue();
        assertThat(thread.messages()).extracting(ChatMessageDto::id)
                .containsExactlyElementsOf(LongStream.rangeClosed(102, 131).boxed().toList());
    }

    @Test
    void beforeId_lastOlderPage_hasNoOlder() {
        conversation();
        given(messages.findByConversation_IdAndIdLessThanOrderByIdDesc(CONVERSATION, 102L, Limit.of(31)))
                .willReturn(List.of(message(101, false), message(100, false)));

        ChatThread thread = service.storeThread(CONVERSATION, null, 102L);

        assertThat(thread.hasOlder()).isFalse();
        assertThat(thread.messages()).extracting(ChatMessageDto::id).containsExactly(100L, 101L);
    }

    @Test
    void afterId_upTo100NewerOldestFirst_hasOlderFalse() {
        conversation();
        given(messages.findByConversation_IdAndIdGreaterThanOrderByIdAsc(CONVERSATION, 41L, Limit.of(100)))
                .willReturn(List.of(message(42, true), message(43, false)));

        ChatThread thread = service.customerThread(ME, 41L, null);

        assertThat(thread.hasOlder()).isFalse();
        assertThat(thread.messages()).extracting(ChatMessageDto::id).containsExactly(42L, 43L);
    }

    @Test
    void bothCursors_400() {
        assertFails(() -> service.customerThread(ME, 1L, 2L), HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "Chỉ gửi afterId hoặc beforeId");
        assertFails(() -> service.storeThread(CONVERSATION, 1L, 2L), HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "Chỉ gửi afterId hoặc beforeId");
    }

    @Test
    void productHiddenLater_cardStaysButNotAvailable_imagesInOneQuery() {
        conversation();
        Product hidden = product(ProductStatus.HIDDEN);
        ChatMessage first = message(8, false);
        first.setProduct(hidden);
        ChatMessage second = message(9, false);
        second.setProduct(hidden);
        given(messages.findByConversation_IdAndIdLessThanOrderByIdDesc(any(), anyLong(), any()))
                .willReturn(List.of(second, first));

        ChatThread thread = service.customerThread(ME, null, null);

        assertThat(thread.messages()).allSatisfy(m -> {
            assertThat(m.product().name()).isEqualTo("Vest nam");
            assertThat(m.product().available()).isFalse();
        });
        verify(media).findByProductIdInAndTypeAndPrimaryTrue(List.of(4L), ProductMediaType.IMAGE);
    }

    // ---------- Đánh dấu đã đọc ----------

    @Test
    void read_onlyOwnSide() {
        conversation();
        given(messages.existsByIdAndConversation_Id(41L, CONVERSATION)).willReturn(true);

        service.readByCustomer(ME, 41);
        verify(conversations).markReadByCustomer(CONVERSATION, 41);
        verify(conversations, never()).markReadByStore(any(), anyLong());

        service.readByStore(CONVERSATION, 41);
        verify(conversations).markReadByStore(CONVERSATION, 41);
    }

    @Test
    void read_messageOfAnotherConversation_404() {
        conversation();

        assertFails(() -> service.readByCustomer(ME, 99), HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy tin nhắn");
        assertFails(() -> service.readByStore(CONVERSATION, 99), HttpStatus.NOT_FOUND, "NOT_FOUND",
                "Không tìm thấy tin nhắn");
        verify(conversations, never()).markReadByCustomer(any(), anyLong());
        verify(conversations, never()).markReadByStore(any(), anyLong());
    }

    @Test
    void read_customerWithoutConversation_isFine() {
        service.readByCustomer(ME, 41);

        verifyNoInteractions(messages);
    }

    // ---------- Danh sách ----------

    @Test
    void list_checksPaging() {
        for (Runnable call : List.<Runnable>of(() -> service.list(null, false, 0, 20),
                () -> service.list(null, false, 1, 0), () -> service.list(null, false, 1, 101),
                () -> service.list("a".repeat(101), false, 1, 20))) {
            assertThatThrownBy(call::run).hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
        }
        verifyNoInteractions(inbox);
    }

    @Test
    void savedMessage_belongsToLockedConversation() {
        ChatConversation c = conversation();
        ArgumentCaptor<ChatMessage> saved = ArgumentCaptor.captor();

        service.sendAsStore(STAFF, CONVERSATION, "Dạ còn ạ");

        verify(messages).save(saved.capture());
        assertThat(saved.getValue().getConversation()).isSameAs(c);
        assertThat(saved.getValue().getSender()).isSameAs(staff);
        assertThat(saved.getValue().getType()).isEqualTo(ChatMessageType.TEXT);
    }
}
