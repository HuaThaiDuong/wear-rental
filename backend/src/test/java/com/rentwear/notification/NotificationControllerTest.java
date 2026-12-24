package com.rentwear.notification;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.rentwear.config.TimeConfig;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

/** Controller + NotificationService thật, chỉ giả repository. */
@WebMvcTest(value = NotificationController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, NotificationService.class, NotificationControllerTest.FixedClock.class})
class NotificationControllerTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private NotificationRepository repository;

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, TimeConfig.VIETNAM);
        }
    }

    private static RequestPostProcessor user(long id) {
        return jwt().jwt(token -> token.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static Notification notification(Instant readAt) {
        Notification n = new Notification();
        n.setId(41L);
        n.setUserId(3L);
        n.setKind(NotificationKind.ORDER_CONFIRMED);
        n.setTitle("Đặt thuê thành công");
        n.setBody("Đơn RW000123, nhận đồ ngày 25/12/2026.");
        n.setLink("/account/rentals/123");
        n.setReadAt(readAt);
        n.setCreatedAt(Instant.parse("2026-12-23T08:00:00Z"));
        return n;
    }

    @Test
    void notLoggedIn_401() throws Exception {
        mockMvc.perform(get("/api/me/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/notifications/read-all")).andExpect(status().isUnauthorized());
    }

    @Test
    void list_shapeAsContract_onlyMine() throws Exception {
        PageRequest page = PageRequest.of(0, 20);
        given(repository.findByUserIdOrderByCreatedAtDescIdDesc(3L, page))
                .willReturn(new PageImpl<>(List.of(notification(null)), page, 21));
        given(repository.countByUserIdAndReadAtIsNull(3L)).willReturn(3L);

        mockMvc.perform(get("/api/me/notifications").with(user(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(41))
                .andExpect(jsonPath("$.items[0].kind").value("ORDER_CONFIRMED"))
                .andExpect(jsonPath("$.items[0].title").value("Đặt thuê thành công"))
                .andExpect(jsonPath("$.items[0].link").value("/account/rentals/123"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-12-23T08:00:00Z"))
                .andExpect(jsonPath("$.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.totalItems").value(21))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.unreadCount").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=0", "limit=0", "limit=51"})
    void list_badPaging_400(String query) throws Exception {
        mockMvc.perform(get("/api/me/notifications?" + query).with(user(3)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void unreadCount() throws Exception {
        given(repository.countByUserIdAndReadAtIsNull(3L)).willReturn(3L);
        mockMvc.perform(get("/api/me/notifications/unread-count").with(user(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));
    }

    @Test
    void read_mine204_twiceStill204_someoneElses404() throws Exception {
        Notification n = notification(null);
        given(repository.findByIdAndUserId(41L, 3L)).willReturn(Optional.of(n));

        mockMvc.perform(post("/api/me/notifications/41/read").with(user(3))).andExpect(status().isNoContent());
        Assertions.assertThat(n.getReadAt()).isEqualTo(NOW);

        Instant earlier = NOW.minusSeconds(60);
        n.setReadAt(earlier);
        mockMvc.perform(post("/api/me/notifications/41/read").with(user(3))).andExpect(status().isNoContent());
        Assertions.assertThat(n.getReadAt()).isEqualTo(earlier);

        mockMvc.perform(post("/api/me/notifications/41/read").with(user(4)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void readAll_onlyMine() throws Exception {
        mockMvc.perform(post("/api/me/notifications/read-all").with(user(3))).andExpect(status().isNoContent());
        verify(repository).markAllRead(3L, NOW);
        verifyNoMoreInteractions(repository);
    }
}
