package com.rentwear.messaging;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.messaging.dto.ChatMessageDto;
import com.rentwear.messaging.dto.ChatProductResponse;
import com.rentwear.messaging.dto.ChatRow;
import com.rentwear.messaging.dto.ChatThread;
import com.rentwear.messaging.model.ChatMessageType;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.Role;

@WebMvcTest(value = {ChatController.class, StaffChatController.class},
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class ChatControllerTest {
    private static final ChatMessageDto PRODUCT_MESSAGE = new ChatMessageDto(41L, false, "Nguyễn Minh Anh",
            "Còn size M không ạ?", ChatMessageType.PRODUCT, new ChatProductResponse(4L, "vest-nam", "Vest nam",
                    "https://img/vest.webp", 300_000L, true), Instant.parse("2026-12-30T08:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private ChatService service;

    private static RequestPostProcessor as(Role role) {
        return jwt().jwt(token -> token.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static MockHttpServletRequestBuilder postJson(String path, String body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String content(String text) {
        return "{\"content\":\"" + text + "\"}";
    }

    // ---------- Quyền ----------

    @Test
    void notLoggedIn_401() throws Exception {
        mockMvc.perform(get("/api/me/chat")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/staff/chats")).andExpect(status().isUnauthorized());
    }

    @Test
    void customer_cannotReachStaffChats() throws Exception {
        for (String path : new String[] {"/api/staff/chats", "/api/staff/chats/5", "/api/staff/chats/unread-count"}) {
            mockMvc.perform(get(path).with(as(Role.CUSTOMER))).andExpect(status().isForbidden());
        }
        mockMvc.perform(postJson("/api/staff/chats/5/messages", content("a")).with(as(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"STAFF", "ADMIN"})
    void staffAndAdmin_haveInbox_notCustomerChat(Role role) throws Exception {
        for (String path : new String[] {"/api/me/chat", "/api/me/chat/unread-count"}) {
            mockMvc.perform(get(path).with(as(role))).andExpect(status().isForbidden());
        }
        mockMvc.perform(postJson("/api/me/chat/messages", content("a")).with(as(role)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/staff/chats/unread-count").with(as(role))).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
    }

    // ---------- Khách ----------

    @Test
    void customerThread_shapeAsContract() throws Exception {
        given(service.customerThread(3L, null, 50L))
                .willReturn(new ChatThread(5L, 3L, "Nguyễn Minh Anh", 40, true, List.of(PRODUCT_MESSAGE)));

        mockMvc.perform(get("/api/me/chat?beforeId=50").with(as(Role.CUSTOMER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$.conversationId").value(5))
                .andExpect(jsonPath("$.customerId").value(3))
                .andExpect(jsonPath("$.customerName").value("Nguyễn Minh Anh"))
                .andExpect(jsonPath("$.otherLastReadId").value(40))
                .andExpect(jsonPath("$.hasOlder").value(true))
                .andExpect(jsonPath("$.messages[0].length()").value(7))
                .andExpect(jsonPath("$.messages[0].id").value(41))
                .andExpect(jsonPath("$.messages[0].fromStore").value(false))
                .andExpect(jsonPath("$.messages[0].senderName").value("Nguyễn Minh Anh"))
                .andExpect(jsonPath("$.messages[0].type").value("PRODUCT"))
                .andExpect(jsonPath("$.messages[0].createdAt").value("2026-12-30T08:00:00Z"))
                .andExpect(jsonPath("$.messages[0].product.length()").value(6))
                .andExpect(jsonPath("$.messages[0].product.slug").value("vest-nam"))
                .andExpect(jsonPath("$.messages[0].product.thumbnailUrl").value("https://img/vest.webp"))
                .andExpect(jsonPath("$.messages[0].product.pricePerDay").value(300_000))
                .andExpect(jsonPath("$.messages[0].product.available").value(true));
    }

    @Test
    void customerThread_noConversationYet() throws Exception {
        given(service.customerThread(3L, null, null))
                .willReturn(new ChatThread(null, 3L, "Nguyễn Minh Anh", 0, false, List.of()));

        mockMvc.perform(get("/api/me/chat").with(as(Role.CUSTOMER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(nullValue()))
                .andExpect(jsonPath("$.messages").isEmpty());
    }

    @Test
    void customerSends_201_contentTrimmedBeforeLengthCheck() throws Exception {
        String longest = "a".repeat(2000);
        given(service.sendAsCustomer(3L, longest, 4L)).willReturn(PRODUCT_MESSAGE);

        mockMvc.perform(postJson("/api/me/chat/messages",
                "{\"content\":\" \\n" + longest + " \\n\",\"productId\":4}").with(as(Role.CUSTOMER)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(41));

        verify(service).sendAsCustomer(3L, longest, 4L);
    }

    @Test
    void emptyOrTooLongContent_400() throws Exception {
        for (String body : new String[] {"{}", content(""), content(" \\n\\t "),
                content("a".repeat(2001))}) {
            mockMvc.perform(postJson("/api/me/chat/messages", body).with(as(Role.CUSTOMER)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
            mockMvc.perform(postJson("/api/staff/chats/5/messages", body).with(as(Role.STAFF)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        verifyNoInteractions(service);
    }

    /** Từ chối, không lặng lẽ bỏ ký tự 0 rồi gửi phần còn lại. */
    @Test
    void nullCharacter_400() throws Exception {
        for (String path : new String[] {"/api/me/chat/messages", "/api/staff/chats/5/messages"}) {
            mockMvc.perform(postJson(path, content("a\\u0000b"))
                    .with(as(path.startsWith("/api/me") ? Role.CUSTOMER : Role.STAFF)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void tooFast_429() throws Exception {
        given(service.sendAsCustomer(any(), any(), any()))
                .willThrow(ApiException.tooManyRequests("TOO_MANY_REQUESTS", "Bạn gửi tin quá nhanh", 60));

        mockMvc.perform(postJson("/api/me/chat/messages", content("a")).with(as(Role.CUSTOMER)))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.message").value("Bạn gửi tin quá nhanh, thử lại sau 1 phút"));
    }

    @Test
    void read_204_lastMessageIdRequired() throws Exception {
        mockMvc.perform(postJson("/api/me/chat/read", "{\"lastMessageId\":41}").with(as(Role.CUSTOMER)))
                .andExpect(status().isNoContent());
        mockMvc.perform(postJson("/api/staff/chats/5/read", "{\"lastMessageId\":41}").with(as(Role.ADMIN)))
                .andExpect(status().isNoContent());
        verify(service).readByCustomer(3L, 41);
        verify(service).readByStore(5L, 41);

        mockMvc.perform(postJson("/api/me/chat/read", "{}").with(as(Role.CUSTOMER)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void customerUnreadCount() throws Exception {
        given(service.unreadForCustomer(3L)).willReturn(2L);

        mockMvc.perform(get("/api/me/chat/unread-count").with(as(Role.CUSTOMER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
    }

    // ---------- Nhân viên ----------

    @Test
    void staffList_shapeAndDefaults() throws Exception {
        given(service.list(null, false, 1, 20)).willReturn(new PageResponse<>(List.of(new ChatRow(5L, 12L,
                "Nguyễn Minh Anh", "0912345678", "Còn size M không ạ?", false, "Vest nam",
                Instant.parse("2026-12-30T08:00:00Z"), 2)), 1, 20, 1, 1));

        mockMvc.perform(get("/api/staff/chats").with(as(Role.STAFF))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].length()").value(9))
                .andExpect(jsonPath("$.items[0].id").value(5))
                .andExpect(jsonPath("$.items[0].customerId").value(12))
                .andExpect(jsonPath("$.items[0].customerName").value("Nguyễn Minh Anh"))
                .andExpect(jsonPath("$.items[0].customerPhone").value("0912345678"))
                .andExpect(jsonPath("$.items[0].lastMessage").value("Còn size M không ạ?"))
                .andExpect(jsonPath("$.items[0].lastFromStore").value(false))
                .andExpect(jsonPath("$.items[0].lastProductName").value("Vest nam"))
                .andExpect(jsonPath("$.items[0].lastMessageAt").value("2026-12-30T08:00:00Z"))
                .andExpect(jsonPath("$.items[0].unreadCount").value(2));

        mockMvc.perform(get("/api/staff/chats?q=minh&unread=true&page=2&limit=5").with(as(Role.ADMIN)))
                .andExpect(status().isOk());
        verify(service).list("minh", true, 2, 5);
    }

    @Test
    void staffThreadAndReply() throws Exception {
        given(service.storeThread(5L, 41L, null))
                .willReturn(new ChatThread(5L, 12L, "Nguyễn Minh Anh", 0, false, List.of()));
        given(service.sendAsStore(3L, 5L, "Dạ còn ạ")).willReturn(PRODUCT_MESSAGE);

        mockMvc.perform(get("/api/staff/chats/5?afterId=41").with(as(Role.STAFF))).andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(12)).andExpect(jsonPath("$.messages").isEmpty());
        mockMvc.perform(postJson("/api/staff/chats/5/messages", content("Dạ còn ạ")).with(as(Role.STAFF)))
                .andExpect(status().isCreated());
    }
}
