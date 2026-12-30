package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** Các danh sách viết bằng SQL tay, gọi với mọi tổ hợp bộ lọc: danh sách khách, hộp chat, lịch tồn kho, lịch trống. */
class ListQueriesIntegrationTest extends PostgresIntegrationTest {

    // ---------- GET /api/staff/customers (CustomerStatsQuery) ----------

    @Test
    void customers_everyFilterAndSort() throws Exception {
        Account staff = staff();
        String group = "Nguyễn Thị Hồ Ly " + next();
        Account noOrder = named(customer(), group + " A");
        Account lateOnce = named(customer(), group + " B");
        Account overdue = named(customer(), group + " C");
        Account noShow = named(customer(), group + " D");
        Instant now = clock.instant();
        LocalDate today = today();

        // B: hai đơn, một đơn trả trễ. Đã thu 700.000, đã hoàn 100.000, khoản hoàn đang chờ không tính → 600.000
        long completed = insertOrder(lateOnce.id(), "ONLINE", "COMPLETED", now.minus(20, ChronoUnit.DAYS),
                today.minusDays(18), today.minusDays(17), 200_000, 500_000);
        jdbc.update("UPDATE rental_order_items SET late_days = 1, late_fee = 50000, damage_fee = 0 WHERE id = ?",
                insertLine(completed, item(product(100_000, 500_000)), today.minusDays(18), today.minusDays(17),
                        200_000, false));
        insertPayment(completed, "CHARGE", "RENTAL", "PAID", 700_000, now);
        insertPayment(completed, "REFUND", "DEPOSIT_REFUND", "PAID", 100_000, now);
        insertPayment(completed, "REFUND", "OVERPAY_REFUND", "PENDING", 10_000, now);
        insertOrder(lateOnce.id(), "ONLINE", "COMPLETED", now.minus(9, ChronoUnit.DAYS), today.minusDays(8),
                today.minusDays(8), 100_000, 0);
        // C: đang giữ đồ quá hạn
        insertOrder(overdue.id(), "WALK_IN", "PICKED_UP", now.minus(5, ChronoUnit.DAYS), today.minusDays(4),
                today.minusDays(1), 400_000, 0);
        // D: một lần không tới nhận
        long missed = insertOrder(noShow.id(), "ONLINE", "CANCELLED", now.minus(3, ChronoUnit.DAYS),
                today.minusDays(2), today.minusDays(2), 100_000, 0);
        jdbc.update("INSERT INTO order_events (order_id, type, message) VALUES (?, 'NO_SHOW', 'x')", missed);

        Map<String, List<Account>> byRisk = Map.of("", List.of(noOrder, lateOnce, overdue, noShow),
                "LOW", List.of(noOrder), "MEDIUM", List.of(lateOnce, noShow), "HIGH", List.of(overdue),
                "MEDIUM,HIGH", List.of(lateOnce, noShow, overdue));
        for (String sort : List.of("recent", "orders", "spent", "newest")) {
            for (Map.Entry<String, List<Account>> risk : byRisk.entrySet()) {
                // Gõ không dấu, chữ thường vẫn ra
                JsonNode page = customers(staff, group.toLowerCase().replace("ễ", "e").replace("ị", "i"),
                        risk.getKey(), sort);
                assertThat(ids(page)).as("sort=%s risk=%s", sort, risk.getKey())
                        .containsExactlyInAnyOrderElementsOf(risk.getValue().stream().map(Account::id).toList());
                assertThat(page.path("totalItems").asInt()).isEqualTo(risk.getValue().size());
                // Mức rủi ro tính bằng Java (CustomerRisk.of) khớp với bộ lọc tính bằng SQL (CustomerRisk.SQL)
                if (!risk.getKey().isEmpty()) {
                    assertThat(values(page, "risk")).isSubsetOf(risk.getKey().split(","));
                }
            }
        }
        assertThat(ids(customers(staff, group, "", "recent")))
                .containsExactly(noShow.id(), overdue.id(), lateOnce.id(), noOrder.id());
        assertThat(ids(customers(staff, group, "", "newest")))
                .containsExactly(noShow.id(), overdue.id(), lateOnce.id(), noOrder.id());
        JsonNode top = customers(staff, group, "", "spent").path("items").get(0);
        assertThat(top.path("id").asLong()).isEqualTo(lateOnce.id());
        assertThat(top.path("totalSpent").asLong()).isEqualTo(600_000);
        assertThat(top.path("orderCount").asLong()).isEqualTo(2);
        assertThat(ids(customers(staff, group, "", "orders")).getFirst()).isEqualTo(lateOnce.id());

        // Tìm theo SĐT, email; ký tự đại diện của LIKE được coi là chữ thường
        assertThat(ids(customers(staff, overdue.phone(), "", "recent"))).containsExactly(overdue.id());
        String email = jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, noShow.id());
        assertThat(ids(customers(staff, email.toUpperCase(), "", "recent"))).containsExactly(noShow.id());
        for (String wildcard : List.of("%", "_", "\\")) {
            assertThat(customers(staff, wildcard, "", "recent").path("totalItems").asInt()).isZero();
        }
        // Không tìm gì: đủ mọi khách, ba mức rủi ro cộng lại bằng tổng
        int all = customers(staff, "", "", "recent").path("totalItems").asInt();
        assertThat(all).isEqualTo((int) count("users WHERE role = 'CUSTOMER'"));
        assertThat(customers(staff, "", "LOW", "spent").path("totalItems").asInt()
                + customers(staff, "", "MEDIUM", "orders").path("totalItems").asInt()
                + customers(staff, "", "HIGH", "newest").path("totalItems").asInt()).isEqualTo(all);
        // Phân trang
        JsonNode second = get("/api/staff/customers", staff, "q", group, "page", "2", "limit", "3").expect(200).body();
        assertThat(ids(second)).containsExactly(noOrder.id());
        assertThat(second.path("totalPages").asInt()).isEqualTo(2);
        get("/api/staff/customers", staff, "sort", "sai").expect(400);
    }

    private JsonNode customers(Account staff, String q, String risk, String sort) throws Exception {
        List<String> params = new ArrayList<>(List.of("q", q, "sort", sort, "limit", "100"));
        if (!risk.isEmpty()) {
            params.addAll(List.of("risk", risk));
        }
        return get("/api/staff/customers", staff, params.toArray(String[]::new)).expect(200).body();
    }

    // ---------- GET /api/staff/chats (ChatInboxQuery) ----------

    @Test
    void chatInbox_everyFilter() throws Exception {
        Account staff = staff();
        String group = "Trần Thị Mèo Mun " + next();
        Account twoUnread = named(customer(), group + " A");
        Account answered = named(customer(), group + " B");
        Account productQuestion = named(customer(), group + " C");
        say(twoUnread, Map.of("content", "Tin 1"));
        say(twoUnread, Map.of("content", "Tin 2"));
        long asked = say(answered, Map.of("content", "Tin 3"));
        Long product = product(100_000, 0);
        say(productQuestion, Map.of("content", "Mẫu này còn không?", "productId", product));
        Long conversation = jdbc.queryForObject("SELECT id FROM chat_conversations WHERE customer_id = ?", Long.class,
                answered.id());
        post("/api/staff/chats/" + conversation + "/messages", staff, Map.of("content", "Còn ạ")).expect(201);
        post("/api/staff/chats/" + conversation + "/read", staff, Map.of("lastMessageId", asked)).expect(204);

        for (String q : List.of(group, "tran thi meo mun" + group.substring(group.lastIndexOf(' ')))) {
            // Hội thoại có tin mới nhất đứng đầu
            assertThat(values(chats(staff, "q", q), "customerId"))
                    .containsExactly(answered.id() + "", productQuestion.id() + "", twoUnread.id() + "");
            assertThat(values(chats(staff, "q", q, "unread", "true"), "customerId"))
                    .containsExactly(productQuestion.id() + "", twoUnread.id() + "");
        }
        assertThat(values(chats(staff, "q", group), "unreadCount")).containsExactly("0", "1", "2");
        assertThat(values(chats(staff, "q", group), "lastFromStore")).containsExactly("true", "false", "false");
        assertThat(values(chats(staff, "q", productQuestion.phone()), "lastProductName"))
                .containsExactly(jdbc.queryForObject("SELECT name FROM products WHERE id = ?", String.class, product));
        assertThat(chats(staff, "q", answered.phone(), "unread", "true").path("totalItems").asInt()).isZero();
        for (String wildcard : List.of("%", "_", "\\")) {
            assertThat(chats(staff, "q", wildcard).path("totalItems").asInt()).isZero();
        }
        assertThat(chats(staff).path("totalItems").asInt()).isEqualTo((int) count("chat_conversations"));
        assertThat(chats(staff, "unread", "true").path("totalItems").asInt())
                .isEqualTo(get("/api/staff/chats/unread-count", staff).expect(200).body().path("count").asInt());
        JsonNode second = chats(staff, "q", group, "page", "2", "limit", "2");
        assertThat(values(second, "customerId")).containsExactly(twoUnread.id() + "");
        assertThat(second.path("totalPages").asInt()).isEqualTo(2);
    }

    private long say(Account customer, Map<String, Object> message) throws Exception {
        return post("/api/me/chat/messages", customer, message).expect(201).id();
    }

    private JsonNode chats(Account staff, String... params) throws Exception {
        return get("/api/staff/chats", staff, params).expect(200).body();
    }

    // ---------- GET /api/staff/timeline (TimelineService), /api/products/{slug}/calendar (AvailabilityService) -------

    private record Piece(Long id, String code, String size, String status) {
    }

    @Test
    void timeline_everyFilter() throws Exception {
        Account staff = staff();
        LocalDate today = today();
        Long product = product(100_000, 0);
        String name = jdbc.queryForObject("SELECT name FROM products WHERE id = ?", String.class, product);
        Piece booked = piece(product, "S", "AVAILABLE");
        Piece cleaning = piece(product, "M", "CLEANING");
        Piece late = piece(product, "L", "RENTED");
        Piece retired = piece(product, "M", "RETIRED");
        List<Piece> pieces = List.of(booked, cleaning, late, retired);
        long next = insertOrder(customer().id(), "ONLINE", "CONFIRMED", clock.instant(), today.plusDays(2),
                today.plusDays(3), 200_000, 0);
        insertLine(next, booked.id(), today.plusDays(2), today.plusDays(3), 200_000, true);
        long overdue = insertOrder(customer().id(), "ONLINE", "PICKED_UP", clock.instant(), today.minusDays(4),
                today.minusDays(2), 300_000, 0);
        insertLine(overdue, late.id(), today.minusDays(4), today.minusDays(2), 300_000, true);
        jdbc.update("INSERT INTO maintenance_tickets (product_item_id, type, created_at, updated_at) "
                + "VALUES (?, 'CLEANING', now(), now())", cleaning.id());

        int calls = 0;
        for (String q : List.of("", name, name.toLowerCase().replace("áo thử số", "ao thu so"), booked.code())) {
            for (String size : List.of("", "S", "M", "L", "XL")) {
                for (String status : List.of("", "AVAILABLE", "AVAILABLE,CLEANING", "RENTED,REPAIR,RETIRED")) {
                    List<Long> expected = pieces.stream()
                            .filter(p -> !q.equals(booked.code()) || p == booked)
                            .filter(p -> size.isEmpty() || p.size().equals(size))
                            .filter(p -> status.isEmpty() || List.of(status.split(",")).contains(p.status()))
                            .map(Piece::id).toList();
                    JsonNode page = timeline(staff, "productId", product + "", "q", q, "size", size, "status", status);
                    assertThat(ids(page, "itemId")).as("q=%s size=%s status=%s", q, size, status)
                            .containsExactlyInAnyOrderElementsOf(expected);
                    assertThat(page.path("totalItems").asInt()).isEqualTo(expected.size());
                    calls++;
                }
            }
        }
        assertThat(calls).isEqualTo(80);

        // Thanh trên lịch: đơn sắp tới, đơn quá hạn kéo tới hôm nay, phiếu giặt chưa xong
        JsonNode all = timeline(staff, "productId", product + "");
        assertThat(segment(all, booked)).isEqualTo("ORDER " + today.plusDays(2) + " " + today.plusDays(3));
        assertThat(segment(all, late)).isEqualTo("ORDER " + today + " " + today);
        assertThat(segment(all, cleaning)).startsWith("MAINTENANCE ");
        assertThat(segment(all, retired)).isEmpty();
        // Khoảng ngày khác
        assertThat(segment(timeline(staff, "productId", product + "", "from", today.minusDays(6) + "", "days", "7"),
                late)).isEqualTo("ORDER " + today.minusDays(4) + " " + today);
        assertThat(segment(timeline(staff, "productId", product + "", "from", today.plusDays(4) + "", "days", "31"),
                booked)).isEmpty();
        // Không lọc theo sản phẩm, phân trang
        assertThat(timeline(staff).path("totalItems").asInt()).isEqualTo((int) count("product_items"));
        assertThat(timeline(staff, "productId", product + "", "page", "2", "limit", "3").path("items").size())
                .isEqualTo(1);
        get("/api/staff/timeline", staff, "days", "6").expect(400);
    }

    private JsonNode timeline(Account staff, String... params) throws Exception {
        List<String> used = new ArrayList<>();
        for (int i = 0; i < params.length; i += 2) {
            if (!params[i + 1].isEmpty()) {
                used.addAll(List.of(params[i], params[i + 1]));
            }
        }
        return get("/api/staff/timeline", staff, used.toArray(String[]::new)).expect(200).body();
    }

    private static String segment(JsonNode page, Piece piece) {
        JsonNode item = StreamSupport.stream(page.path("items").spliterator(), false)
                .filter(i -> i.path("itemId").asLong() == piece.id()).findFirst().orElseThrow();
        assertThat(item.path("segments").size()).isLessThanOrEqualTo(1);
        JsonNode s = item.path("segments").path(0);
        return s.isMissingNode() ? "" : Stream.of("kind", "start", "end").map(f -> s.path(f).asString())
                .collect(Collectors.joining(" "));
    }

    @Test
    void customerCalendar_countsFreePiecesPerDay() throws Exception {
        Long product = product(100_000, 0);
        String slug = jdbc.queryForObject("SELECT slug FROM products WHERE id = ?", String.class, product);
        Piece ready = piece(product, "M", "AVAILABLE");
        piece(product, "M", "CLEANING");
        piece(product, "M", "REPAIR");
        piece(product, "S", "AVAILABLE");
        LocalDate today = today();
        long order = insertOrder(customer().id(), "ONLINE", "CONFIRMED", clock.instant(), today.plusDays(1),
                today.plusDays(2), 200_000, 0);
        insertLine(order, ready.id(), today.plusDays(1), today.plusDays(2), 200_000, true);

        JsonNode days = get("/api/products/" + slug + "/calendar", null, "size", "M", "from", today + "", "to",
                today.plusDays(3) + "").expect(200).body().path("days");

        // Hôm nay chỉ tính bộ đang có ở cửa hàng; từ mai tính cả bộ đang giặt; bộ đang sửa không tính
        assertThat(StreamSupport.stream(days.spliterator(), false)
                .map(d -> d.path("date").asString() + " " + d.path("freeCount").asInt()))
                .containsExactly(today + " 1", today.plusDays(1) + " 1", today.plusDays(2) + " 1",
                        today.plusDays(3) + " 2");
    }

    // ---------- Dùng chung ----------

    private Account named(Account a, String name) {
        jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", name, a.id());
        return new Account(a.id(), name, a.phone(), a.token());
    }

    private Piece piece(Long product, String size, String status) {
        Long id = item(product, size, status);
        return new Piece(id, jdbc.queryForObject("SELECT code FROM product_items WHERE id = ?", String.class, id),
                size, status);
    }

    private static List<Long> ids(JsonNode page) {
        return ids(page, "id");
    }

    private static List<Long> ids(JsonNode page, String field) {
        return values(page, field).stream().map(Long::valueOf).toList();
    }

    private static List<String> values(JsonNode page, String field) {
        return StreamSupport.stream(page.path("items").spliterator(), false).map(i -> i.path(field).asString())
                .toList();
    }
}
