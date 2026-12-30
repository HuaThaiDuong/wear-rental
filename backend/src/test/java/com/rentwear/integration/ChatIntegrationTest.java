package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class ChatIntegrationTest extends PostgresIntegrationTest {

    @RepeatedTest(10)
    void firstTwoMessagesTogether_oneConversation() throws Exception {
        Account customer = customer();

        List<Reply> replies = together(() -> say(customer, "Tin từ tab 1"), () -> say(customer, "Tin từ tab 2"));

        assertThat(replies).extracting(Reply::status).containsOnly(201);
        assertThat(count("chat_conversations WHERE customer_id = ?", customer.id())).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT m.content FROM chat_messages m JOIN chat_conversations c "
                + "ON c.id = m.conversation_id WHERE c.customer_id = ?", String.class, customer.id()))
                .containsExactlyInAnyOrder("Tin từ tab 1", "Tin từ tab 2");
    }

    /**
     * Đã đọc tính theo phía cửa hàng: tin của đồng nghiệp không phải tin chưa đọc, một người đọc là cả cửa hàng đã đọc.
     */
    @Test
    void oneStaffReads_wholeStoreHasRead() throws Exception {
        Account customer = customer();
        Account staffA = staff();
        Account staffB = staff();
        say(customer, "Áo còn size M không ạ?").expect(201);
        long lastFromCustomer = say(customer, "Mình cần cuối tuần này").expect(201).id();
        long conversation = inboxRow(customer, staffA).path("id").asLong();

        post("/api/staff/chats/" + conversation + "/messages", staffA, Map.of("content", "Dạ còn ạ")).expect(201);

        assertThat(inboxRow(customer, staffB).path("unreadCount").asLong()).as("chỉ 2 tin của khách").isEqualTo(2);
        post("/api/staff/chats/" + conversation + "/read", staffB, Map.of("lastMessageId", lastFromCustomer))
                .expect(204);
        for (Account staff : List.of(staffA, staffB)) {
            assertThat(inboxRow(customer, staff).path("unreadCount").asLong()).isZero();
            assertThat(get("/api/staff/chats", staff, "q", customer.name(), "unread", "true").expect(200)
                    .body().path("totalItems").asLong()).isZero();
        }
        assertThat(get("/api/me/chat/unread-count", customer).expect(200).body().path("count").asLong())
                .as("khách chưa đọc câu trả lời").isEqualTo(1);
    }

    private Reply say(Account customer, String content) throws Exception {
        return post("/api/me/chat/messages", customer, Map.of("content", content));
    }

    private JsonNode inboxRow(Account customer, Account staff) throws Exception {
        JsonNode items = get("/api/staff/chats", staff, "q", customer.name()).expect(200).body().path("items");
        assertThat(items.size()).isEqualTo(1);
        return items.get(0);
    }
}
