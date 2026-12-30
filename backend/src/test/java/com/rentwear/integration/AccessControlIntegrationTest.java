package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import tools.jackson.databind.JsonNode;

/** Ai được gọi API nào, và chỉ thấy dữ liệu của mình. Danh sách API lấy từ mapping của app, không liệt kê tay. */
class AccessControlIntegrationTest extends PostgresIntegrationTest {
    /**
     * Mọi API không cần đăng nhập, khớp các dòng permitAll trong SecurityConfig. Thêm một API công khai thì test đỏ cho
     * tới khi ghi thêm vào đây: không có API nào lỡ mở ra mà không ai biết.
     */
    private static final Set<String> PUBLIC = Set.of(
            "POST /api/auth/register", "POST /api/auth/login", "POST /api/auth/forgot-password",
            "POST /api/auth/reset-password",
            "GET /api/categories", "GET /api/categories/{slug}/size-chart", "GET /api/occasions", "GET /api/policies",
            "GET /api/products", "GET /api/products/search", "GET /api/products/{slug}",
            "GET /api/products/{slug}/calendar", "GET /api/products/{slug}/quote", "GET /api/products/{slug}/reviews",
            "GET /api/stores", "GET /api/stores/{id}", "GET /api/health",
            "GET /api/payments/vnpay/ipn", "GET /api/payments/vnpay/return");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    // ---------- 1. Dữ liệu của khách khác ----------

    /** Một lần gọi API trên đơn của khách khác. */
    private record OrderCall(String endpoint, long order, Object body) {
    }

    @Test
    void anotherCustomersOrder_everyEndpointAnswers404_orderUnchanged() throws Exception {
        Account owner = customer();
        Account attacker = customer();
        Long product = product(100_000, 300_000);
        for (int i = 0; i < 3; i++) {
            item(product);
        }
        LocalDate end = today().plusDays(2);
        long rented = placePaidOrder(owner, product, today().plusDays(1), end, 1);
        clock.travel(Duration.ofDays(1));
        pickUp(staff(), rented);
        long pending = placeOrder(owner, product, today().plusDays(5), today().plusDays(6), 1);
        long returned = insertOrder(owner.id(), "ONLINE", "COMPLETED", clock.instant().minus(9, ChronoUnit.DAYS),
                today().minusDays(8), today().minusDays(7), 200_000, 300_000);
        insertLine(returned, item(product), today().minusDays(8), today().minusDays(7), 200_000, false);

        // Thứ tự này để ở cuối test chính chủ gọi lại được lần lượt từng API
        List<OrderCall> calls = List.of(
                new OrderCall("GET /api/me/orders/{id}", pending, null),
                new OrderCall("POST /api/me/orders/{id}/payment", pending, null),
                new OrderCall("POST /api/me/orders/{id}/payment/refresh", pending, null),
                new OrderCall("POST /api/me/orders/{id}/pay-on-pickup", pending, null),
                new OrderCall("POST /api/me/orders/{id}/cancel", pending, Map.of("reason", "phá")),
                new OrderCall("GET /api/me/orders/{id}/contract", rented, null),
                new OrderCall("GET /api/me/orders/{id}/extension", rented, null),
                new OrderCall("POST /api/me/orders/{id}/extensions", rented, Map.of("newEndDate", end.plusDays(1))),
                new OrderCall("GET /api/me/orders/{id}/reviews", returned, null),
                new OrderCall("POST /api/me/orders/{id}/reviews", returned, Map.of("productId", product, "rating", 1)),
                new OrderCall("POST /api/me/orders/{id}/reorder", pending, null));
        assertThat(calls).extracting(OrderCall::endpoint).as("đủ mọi API nhận mã đơn của khách")
                .containsExactlyInAnyOrderElementsOf(endpoints().stream()
                        .filter(e -> e.contains(" /api/me/orders/{id}")).toList());
        List<Object> before = snapshot(rented, pending, returned);

        for (OrderCall c : calls) {
            Reply reply = call(c, c.order(), attacker);
            assertThat(reply.status()).as(c.endpoint()).isEqualTo(404);
            // Giống hệt đơn không tồn tại: không đoán được mã đơn nào là thật
            assertThat(text(reply)).as(c.endpoint()).isEqualTo(text(call(c, 999_999_999L, attacker)))
                    .doesNotContain(owner.name(), owner.phone());
        }
        assertThat(get("/api/me/orders", attacker).expect(200).body().path("totalItems").asInt()).isZero();
        assertThat(snapshot(rented, pending, returned)).isEqualTo(before);

        // Chính chủ gọi y như vậy thì được: 404 ở trên là do sai người, không phải do request sai
        for (OrderCall c : calls) {
            assertThat(call(c, c.order(), owner).status()).as("chính chủ: " + c.endpoint()).isIn(200, 201);
        }
    }

    private Reply call(OrderCall c, long order, Account as) throws Exception {
        String[] endpoint = c.endpoint().split(" ");
        return call(HttpMethod.valueOf(endpoint[0]), endpoint[1].replace("{id}", "" + order), as, c.body());
    }

    private List<Object> snapshot(long... orders) {
        List<Object> rows = new ArrayList<>();
        for (long id : orders) {
            rows.add(order(id));
            rows.add(payments(id));
            rows.add(count("order_extensions WHERE order_id = ?", id));
            rows.add(count("reviews WHERE order_id = ?", id));
        }
        return rows;
    }

    /** Giỏ, mã giảm giá, lịch thử, thông báo, tin chat: mọi API còn lại nhận mã dữ liệu riêng của một khách. */
    @Test
    void anotherCustomersCartFittingNotificationChat_404_unchanged() throws Exception {
        assertThat(endpoints().stream().filter(e -> e.contains(" /api/me/") && e.contains("{")
                && !e.contains("/orders/"))).as("API mới nhận mã trong đường dẫn thì thêm vào test này")
                .containsExactlyInAnyOrder("PATCH /api/me/cart/{id}", "DELETE /api/me/cart/{id}",
                        "POST /api/me/fittings/{id}/cancel", "POST /api/me/notifications/{id}/read",
                        // Mã sản phẩm công khai, không phải dữ liệu riêng
                        "PUT /api/me/wishlist/{productId}", "DELETE /api/me/wishlist/{productId}");
        Account owner = customer();
        Account attacker = customer();
        Long product = product(100_000, 300_000);
        item(product);
        long cart = addToCart(owner, product, today().plusDays(5), today().plusDays(6), 1);
        long fitting = post("/api/me/fittings", owner, Map.of("date", today().plusDays(2), "hour", 10,
                "customerName", owner.name(), "customerPhone", owner.phone(),
                "items", List.of(Map.of("productId", product)))).expect(201).id();
        long notification = jdbc.queryForObject("INSERT INTO notifications (user_id, kind, title, body, dedupe_key) "
                + "VALUES (?, 'ORDER_CONFIRMED', 'x', 'x', ?) RETURNING id", Long.class, owner.id(), "sec-" + next());
        long message = post("/api/me/chat/messages", owner, Map.of("content", "riêng tư")).expect(201).id();
        post("/api/me/chat/messages", attacker, Map.of("content", "x")).expect(201);

        call(HttpMethod.PATCH, "/api/me/cart/" + cart, attacker, Map.of("quantity", 2)).expect(404);
        call(HttpMethod.DELETE, "/api/me/cart/" + cart, attacker, null).expect(404);
        checkout(attacker, cart, null).expect(404);
        get("/api/me/vouchers", attacker, "cartItemIds", "" + cart).expect(404);
        post("/api/me/vouchers/check", attacker, Map.of("code", "X", "cartItemIds", List.of(cart))).expect(404);
        post("/api/me/fittings/" + fitting + "/cancel", attacker, null).expect(404);
        post("/api/me/notifications/" + notification + "/read", attacker, null).expect(404);
        post("/api/me/chat/read", attacker, Map.of("lastMessageId", message)).expect(404);
        assertThat(text(get("/api/me/chat", attacker).expect(200))).doesNotContain("riêng tư", owner.name());

        assertThat(count("cart_items WHERE id = ? AND quantity = 1", cart)).isEqualTo(1);
        assertThat(count("fitting_appointments WHERE id = ? AND status = 'BOOKED'", fitting)).isEqualTo(1);
        assertThat(count("notifications WHERE id = ? AND read_at IS NULL", notification)).isEqualTo(1);
    }

    // ---------- 2. Vai trò ----------

    @Test
    void everyEndpoint_rejectsMissingTokenAndWrongRole() throws Exception {
        Account customer = customer();
        Account staff = staff();
        Set<String> open = new TreeSet<>();
        List<String> wrong = new ArrayList<>();
        int staffPaths = 0;
        int adminPaths = 0;
        for (String endpoint : endpoints()) {
            HttpMethod method = HttpMethod.valueOf(endpoint.split(" ")[0]);
            String path = endpoint.split(" ")[1].replaceAll("\\{[^}]+}", "1");
            // Không có body: API công khai trả 400, không đăng ký hay đăng nhập gì
            Reply anonymous = path.startsWith("/api/auth/") ? postFromNewIp(path, Map.of())
                    : call(method, path, null, null);
            if (anonymous.status() != 401 && anonymous.status() != 403) {
                open.add(endpoint);
            } else if (!anonymous.code().equals("UNAUTHORIZED")) {
                wrong.add(endpoint + " không token: " + anonymous.status() + " " + anonymous.body());
            }
            boolean admin = path.startsWith("/api/admin/");
            if (admin || path.startsWith("/api/staff/")) {
                requireForbidden(wrong, endpoint, "khách", call(method, path, customer, null));
                staffPaths += admin ? 0 : 1;
            }
            if (admin) {
                requireForbidden(wrong, endpoint, "nhân viên", call(method, path, staff, null));
                adminPaths++;
            }
        }

        System.out.printf("%n scanned=%d staff=%d admin=%d public=%d%n", endpoints().size(), staffPaths, adminPaths,
                open.size());
        open.forEach(e -> System.out.println(" public " + e));

        assertThat(wrong).isEmpty();
        assertThat(open).containsExactlyInAnyOrderElementsOf(PUBLIC);
        assertThat(staffPaths).isPositive();
        assertThat(adminPaths).isPositive();
    }

    private static void requireForbidden(List<String> wrong, String endpoint, String who, Reply reply) {
        if (reply.status() != 403 || !reply.code().equals("FORBIDDEN")) {
            wrong.add(endpoint + " " + who + ": " + reply.status() + " " + reply.body());
        }
    }

    /** "GET /api/products/{slug}" của mọi controller trong com.rentwear, đọc từ Spring MVC. */
    private Set<String> endpoints() {
        Set<String> all = mapping.getHandlerMethods().entrySet().stream()
                .filter(e -> e.getValue().getBeanType().getPackageName().startsWith("com.rentwear"))
                .flatMap(e -> {
                    // Không ghi rõ GET/POST là nhận mọi kiểu, bộ quét này sẽ bỏ sót
                    assertThat(e.getKey().getMethodsCondition().getMethods()).as("%s", e).isNotEmpty();
                    return e.getKey().getMethodsCondition().getMethods().stream()
                            .flatMap(m -> e.getKey().getPatternValues().stream().map(p -> m + " " + p));
                }).collect(Collectors.toCollection(TreeSet::new));
        assertThat(all).hasSizeGreaterThan(100);
        return all;
    }

    // ---------- 3. Tự nâng quyền ----------

    @Test
    void registerOrEditProfileWithRoleAdmin_roleStaysCustomer() throws Exception {
        String email = "sec" + next() + "@rentwear.test";
        Map<String, Object> forged = new LinkedHashMap<>(Map.of("role", "ADMIN", "status", "LOCKED", "id", 1,
                "tokenVersion", 9, "mustChangePassword", true, "authorities", List.of("ROLE_ADMIN")));
        forged.putAll(Map.of("fullName", "Người Thử", "email", email, "phone", "0971234567", "password", "MatKhau123"));

        JsonNode session = postFromNewIp("/api/auth/register", forged).expect(201).body();

        Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
        String account = "users WHERE id = ? AND email = ? AND role = 'CUSTOMER' AND status = 'ACTIVE' "
                + "AND token_version = 0 AND NOT must_change_password";
        assertThat(count(account, id, email)).isEqualTo(1);
        assertThat(session.path("user").path("role").asString()).isEqualTo("CUSTOMER");
        Account me = new Account(id, "Người Thử", "0971234567", session.path("token").asString());

        forged.putAll(Map.of("fullName", "Tên Mới", "email", "khac@rentwear.test"));
        JsonNode profile = call(HttpMethod.PUT, "/api/me", me, forged).expect(200).body();

        assertThat(profile.path("fullName").asString()).as("sửa hồ sơ có chạy").isEqualTo("Tên Mới");
        assertThat(profile.path("role").asString()).isEqualTo("CUSTOMER");
        assertThat(count(account, id, email)).isEqualTo(1);
        // Đăng nhập lại cũng không có quyền quản trị
        Reply login = postFromNewIp("/api/auth/login", Map.of("email", email, "password", "MatKhau123")).expect(200);
        Account again = new Account(id, "", "", login.body().path("token").asString());
        get("/api/staff/ping", again).expect(403);
        get("/api/admin/ping", again).expect(403);
        call(HttpMethod.PATCH, "/api/admin/accounts/" + id + "/role", again, Map.of("role", "ADMIN")).expect(403);
        assertThat(count(account, id, email)).isEqualTo(1);
    }

    // ---------- 10. Chat ----------

    @Test
    void chat_customerCannotUseStoreInbox_andNeverSeesStaffIdentity() throws Exception {
        Account customer = customer();
        Account other = customer();
        Account staff = staff();
        long message = post("/api/me/chat/messages", customer, Map.of("content", "Còn size M không?")).expect(201).id();
        Long conversation = jdbc.queryForObject("SELECT id FROM chat_conversations WHERE customer_id = ?", Long.class,
                customer.id());
        post("/api/staff/chats/" + conversation + "/messages", staff, Map.of("content", "Dạ còn ạ")).expect(201);

        // Kể cả với hội thoại của chính mình
        for (Account a : List.of(customer, other)) {
            get("/api/staff/chats", a).expect(403);
            get("/api/staff/chats/unread-count", a).expect(403);
            assertThat(text(get("/api/staff/chats/" + conversation, a).expect(403))).doesNotContain("Còn size M");
            post("/api/staff/chats/" + conversation + "/messages", a, Map.of("content", "giả nhân viên")).expect(403);
            post("/api/staff/chats/" + conversation + "/read", a, Map.of("lastMessageId", message)).expect(403);
        }
        assertThat(count("chat_messages WHERE conversation_id = ?", conversation)).isEqualTo(2);
        assertThat(count("chat_conversations WHERE id = ? AND store_last_read_id = 0", conversation)).isEqualTo(1);

        String email = jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, staff.id());
        for (String[] params : List.of(new String[0], new String[] {"afterId", "" + message})) {
            Reply thread = get("/api/me/chat", customer, params).expect(200);
            JsonNode answer = thread.body().path("messages").path(thread.body().path("messages").size() - 1);
            assertThat(answer.path("content").asString()).isEqualTo("Dạ còn ạ");
            assertThat(answer.path("senderName").asString()).isEqualTo("RentWear");
            // Không có trường nào khác ngoài các trường này (vd senderId)
            assertThat(answer.propertyNames()).containsExactlyInAnyOrder("id", "fromStore", "senderName", "content",
                    "type", "product", "createdAt");
            assertThat(text(thread)).doesNotContain(staff.name(), staff.phone(), email);
        }
    }

    private static String text(Reply reply) {
        return new String(reply.bytes(), StandardCharsets.UTF_8);
    }
}
