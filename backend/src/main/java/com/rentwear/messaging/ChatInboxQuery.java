package com.rentwear.messaging;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.rentwear.messaging.dto.ChatRow;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;

/** Danh sách hội thoại của nhân viên bằng một câu SQL có phân trang, tin mới nhất trước. */
@Component
@RequiredArgsConstructor
class ChatInboxQuery {
    private static final String FROM = """
            FROM chat_conversations c JOIN users u ON u.id = c.customer_id
            """;
    private static final String ROWS = """
            SELECT c.id, u.id AS customer_id, u.full_name, u.phone, m.content, m.from_store, m.created_at,
                   p.name AS product_name,
                   (SELECT count(*) FROM chat_messages x
                    WHERE x.conversation_id = c.id AND x.id > c.store_last_read_id AND NOT x.from_store) AS unread_count
            """ + FROM + """
            JOIN LATERAL (SELECT * FROM chat_messages WHERE conversation_id = c.id ORDER BY id DESC LIMIT 1) m ON true
            LEFT JOIN products p ON p.id = m.product_id
            """;
    private static final String UNREAD = """
            AND EXISTS (SELECT 1 FROM chat_messages x
                        WHERE x.conversation_id = c.id AND x.id > c.store_last_read_id AND NOT x.from_store)""";
    // Cùng cách tìm với CustomerStatsQuery
    private static final String MATCHES = """
            AND (unaccent(lower(u.full_name)) LIKE unaccent(lower(:q)) ESCAPE '\\'
                 OR u.phone LIKE :phone ESCAPE '\\')""";

    private final EntityManager em;

    /** q: tên (không dấu) hoặc SĐT chứa q, null hoặc trống thì không lọc. */
    Page<ChatRow> search(String q, boolean unreadOnly, PageRequest page) {
        String where = "WHERE true\n" + (unreadOnly ? UNREAD + "\n" : "");
        Map<String, Object> params = new HashMap<>();
        if (q != null && !q.isBlank()) {
            String pattern = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            String digits = q.replaceAll("[\\s.]", "");
            where += MATCHES;
            params.put("q", pattern);
            params.put("phone", digits.matches("\\d+") ? "%" + digits + "%" : pattern);
        }
        long total = ((Number) query("SELECT count(*) " + FROM + where, Long.class, params).getSingleResult())
                .longValue();
        Query rows = query(ROWS + where + "\nORDER BY c.updated_at DESC, c.id DESC LIMIT :limit OFFSET :offset",
                Tuple.class, params);
        rows.setParameter("limit", page.getPageSize()).setParameter("offset", page.getOffset());
        @SuppressWarnings("unchecked")
        List<Tuple> tuples = rows.getResultList();
        return new PageImpl<>(tuples.stream().map(ChatInboxQuery::row).toList(), page, total);
    }

    private Query query(String sql, Class<?> type, Map<String, Object> params) {
        Query query = em.createNativeQuery(sql, type);
        params.forEach(query::setParameter);
        return query;
    }

    private static ChatRow row(Tuple t) {
        return new ChatRow(number(t, "id"), number(t, "customer_id"), t.get("full_name", String.class),
                t.get("phone", String.class), t.get("content", String.class), t.get("from_store", Boolean.class),
                t.get("product_name", String.class), t.get("created_at", Instant.class), number(t, "unread_count"));
    }

    private static long number(Tuple t, String alias) {
        return ((Number) t.get(alias)).longValue();
    }
}
