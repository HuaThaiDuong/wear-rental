package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import tools.jackson.databind.JsonNode;

/** Chuỗi SQL injection vào mọi tham số chữ của mọi API GET. Danh sách tham số đọc từ controller, không liệt kê tay. */
class SqlInjectionIntegrationTest extends PostgresIntegrationTest {
    private static final List<String> PAYLOADS = List.of(
            "' OR '1'='1", "' OR 1=1 --", "') OR 1=1 --", "\\' OR 1=1 --", "%' OR '%'='",
            "' UNION SELECT email, password_hash FROM users --", "(SELECT password_hash FROM users LIMIT 1)",
            "'; DROP TABLE users; --", "'; UPDATE users SET role = 'ADMIN'; --", "id; DROP TABLE rental_orders");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    /** Một tham số chữ của một API; inPath: nằm trong đường dẫn ({slug}, {job}). */
    private record Input(String path, String name, boolean inPath) {
    }

    private Long product;
    private String slug;
    private String phone;

    @Test
    void everyTextParameter_noServerError_noExtraRows_tablesIntact() throws Exception {
        Account customer = customer();
        Account admin = admin();
        oneRowInEveryList(customer, admin);
        List<Input> inputs = textInputs();
        Map<String, Long> before = rowCounts();
        long admins = count("users WHERE role = 'ADMIN'");
        List<String> problems = new ArrayList<>();
        Set<String> searchBoxes = new TreeSet<>();

        for (Input in : inputs) {
            Account as = in.path().startsWith("/api/me/") ? customer
                    : in.path().startsWith("/api/staff/") || in.path().startsWith("/api/admin/") ? admin : null;
            // Không tiêm gì thì API chạy bình thường; ô tìm kiếm (q) phải có sẵn dữ liệu để lộ
            Reply normal = send(in, null, as);
            if (normal.status() != 200 || (in.name().equals("q") && rows(normal.body()) == 0)) {
                problems.add(in + " gọi bình thường: " + normal.status() + ", " + rows(normal.body()) + " dòng");
            }
            if (in.name().equals("q")) {
                searchBoxes.add(in.path());
            }
            for (String payload : PAYLOADS) {
                Reply reply = send(in, payload, as);
                String text = new String(reply.bytes(), StandardCharsets.UTF_8);
                boolean harmless = reply.status() == 200 ? rows(reply.body()) == 0
                        : reply.status() == 400 || reply.status() == 404;
                if (!harmless || text.contains("$2a$")) {
                    problems.add(in + " <- " + payload + ": " + reply.status() + " " + text);
                }
            }
        }
        System.out.printf("%n sql injection: %d text inputs, %d search boxes, %d payloads%n", inputs.size(),
                searchBoxes.size(), PAYLOADS.size());

        assertThat(problems).isEmpty();
        assertThat(searchBoxes).contains("/api/products/search", "/api/staff/orders", "/api/staff/customers",
                "/api/staff/chats", "/api/admin/audit-logs").hasSizeGreaterThanOrEqualTo(14);
        Map<String, Long> after = rowCounts();
        assertThat(after.keySet()).isEqualTo(before.keySet());
        // Luồng thông báo có thể thêm dòng trong lúc quét, nên chỉ kiểm không mất dòng nào
        before.forEach((table, rows) -> assertThat(after.get(table)).as(table).isGreaterThanOrEqualTo(rows));
        assertThat(count("users WHERE role = 'ADMIN'")).isEqualTo(admins);
    }

    /** Chuỗi tiêm chỉ là chữ: tên chứa nó thì tìm ra đúng một dòng đó. */
    @Test
    void payloadInsideAName_isFoundAsPlainText() throws Exception {
        String name = "O'Brien'); DROP TABLE thu" + next() + "; --";
        Account customer = customer();
        jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", name, customer.id());

        JsonNode found = get("/api/staff/customers", staff(), "q", name).expect(200).body();

        assertThat(found.path("totalItems").asInt()).isEqualTo(1);
        assertThat(found.path("items").get(0).path("id").asLong()).isEqualTo(customer.id());
    }

    @Test
    void signInWithInjectedEmail_401() throws Exception {
        for (String email : List.of("'OR'1'='1'--@rentwear.test", "admin'--@rentwear.test")) {
            Reply reply = postFromNewIp("/api/auth/login", Map.of("email", email, "password", "' OR '1'='1"));
            assertThat(reply.status()).as(email).isEqualTo(401);
            assertThat(reply.body().has("token")).isFalse();
        }
    }

    /**
     * BUG-D23-1: PostgreSQL không nhận ký tự 0 và có khi ngắt luôn kết nối. Phải từ chối ở tham số lẫn body JSON, không
     * lặng lẽ bỏ ký tự rồi nhận: mật khẩu, nội dung sẽ khác thứ người dùng gửi.
     */
    @Test
    void nullCharacter_rejected400_inParametersAndJson_nothingSaved() throws Exception {
        Account customer = customer();
        Account admin = admin();
        oneRowInEveryList(customer, admin);
        String text = "a\0b";
        long cart = addToCart(customer, product, today().plusDays(5), today().plusDays(6), 1);
        long order = jdbc.queryForObject("SELECT id FROM rental_orders WHERE user_id = ? AND status = 'CONFIRMED'",
                Long.class, customer.id());
        long conversation = jdbc.queryForObject("SELECT id FROM chat_conversations WHERE customer_id = ?", Long.class,
                customer.id());
        long users = count("users");
        Map<String, Reply> replies = new TreeMap<>();
        for (Input in : textInputs()) {
            replies.put(in.toString(), send(in, text, in.path().startsWith("/api/me/") ? customer : admin));
        }
        replies.put("đăng ký, tên", postFromNewIp("/api/auth/register", Map.of("fullName", text, "email",
                "nul" + next() + "@rentwear.test", "phone", "0971234567", "password", "MatKhau123")));
        replies.put("đăng ký, mật khẩu", postFromNewIp("/api/auth/register", Map.of("fullName", "Khách", "email",
                "nul" + next() + "@rentwear.test", "phone", "0971234567", "password", "MatKhau\0" + "123")));
        replies.put("đăng nhập, email", postFromNewIp("/api/auth/login", Map.of("email", text + "@rentwear.test",
                "password", "x")));
        replies.put("đăng nhập, mật khẩu", postFromNewIp("/api/auth/login", Map.of("email", "a@rentwear.test",
                "password", text)));
        replies.put("quên mật khẩu", postFromNewIp("/api/auth/forgot-password", Map.of("email",
                text + "@rentwear.test")));
        replies.put("hồ sơ", call(HttpMethod.PUT, "/api/me", customer, Map.of("fullName", text, "phone",
                "0971234567")));
        replies.put("ghi chú đơn", post("/api/me/orders", customer, Map.of("cartItemIds", List.of(cart),
                "customerName", customer.name(), "customerPhone", customer.phone(), "note", text)));
        replies.put("lý do hủy", post("/api/me/orders/" + order + "/cancel", customer, Map.of("reason", text)));
        replies.put("chat của khách", post("/api/me/chat/messages", customer, Map.of("content", text)));
        replies.put("chat của shop", post("/api/staff/chats/" + conversation + "/messages", admin,
                Map.of("content", text)));
        replies.put("chuỗi nằm sâu trong danh sách", call(HttpMethod.PUT, "/api/staff/products/" + product + "/media",
                admin, Map.of("media", List.of(Map.of("type", "IMAGE", "url", "https://a.test/" + text + ".jpg")))));

        assertThat(replies).allSatisfy((input, reply) -> {
            assertThat(reply.status()).as(input).isEqualTo(400);
            assertThat(reply.code()).as(input).isEqualTo("BAD_REQUEST");
            assertThat(reply.body().propertyNames()).as(input).containsExactlyInAnyOrder("code", "message");
        });
        assertThat(count("users")).isEqualTo(users);
        assertThat(count("users WHERE id = ? AND full_name = ?", customer.id(), customer.name())).isEqualTo(1);
        assertThat(count("cart_items WHERE id = ?", cart)).as("chưa thành đơn").isEqualTo(1);
        assertThat(status(order)).isEqualTo("CONFIRMED");
        assertThat(count("chat_messages WHERE conversation_id = ?", conversation)).isEqualTo(1);
    }

    // ---------- Quét ----------

    private List<Input> textInputs() {
        List<Input> all = new ArrayList<>();
        mapping.getHandlerMethods().forEach((info, handler) -> {
            if (!handler.getBeanType().getPackageName().startsWith("com.rentwear")
                    || !info.getMethodsCondition().getMethods().contains(RequestMethod.GET)) {
                return;
            }
            String path = info.getPatternValues().iterator().next();
            for (MethodParameter p : handler.getMethodParameters()) {
                p.initParameterNameDiscovery(new DefaultParameterNameDiscoverer());
                Class<?> type = p.nestedIfOptional().getNestedParameterType();
                // List<String> (vd sizes) cũng là chữ. IPN của VNPay nhận Map, có test chữ ký riêng
                boolean text = type == String.class
                        || p.getGenericParameterType().getTypeName().equals("java.util.List<java.lang.String>");
                if (text && (p.hasParameterAnnotation(RequestParam.class)
                        || p.hasParameterAnnotation(PathVariable.class))) {
                    all.add(new Input(path, p.getParameterName(), p.hasParameterAnnotation(PathVariable.class)));
                }
            }
        });
        return all;
    }

    /** payload null: gọi với giá trị hợp lệ. */
    private Reply send(Input in, String payload, Account as) throws Exception {
        List<Object> path = new ArrayList<>();
        Matcher names = Pattern.compile("\\{([^}]+)}").matcher(in.path());
        while (names.find()) {
            path.add(in.inPath() && names.group(1).equals(in.name()) && payload != null ? payload
                    : valid(names.group(1), in.path()));
        }
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(HttpMethod.GET, in.path(),
                path.toArray());
        Map<String, String> params = new HashMap<>();
        if (in.path().endsWith("/calendar")) {
            params.putAll(Map.of("size", "M", "from", "" + today(), "to", "" + today().plusDays(5)));
        } else if (in.path().endsWith("/quote")) {
            params.putAll(Map.of("size", "M", "startDate", "" + today().plusDays(3), "endDate",
                    "" + today().plusDays(4)));
        } else if (in.name().equals("phone")) {
            params.put("phone", phone);
        }
        if (!in.inPath() && payload != null) {
            params.put(in.name(), payload);
        }
        params.forEach(request::param);
        return send(request, as);
    }

    private String valid(String variable, String path) {
        return variable.equals("job") ? "SEND_EMAILS"
                : path.startsWith("/api/categories/")
                        ? jdbc.queryForObject("SELECT min(slug) FROM categories", String.class) : slug;
    }

    /** Số dòng trả về; đối tượng không phải danh sách (chi tiết sản phẩm, báo giá) tính là một dòng. */
    private static long rows(JsonNode body) {
        return body.isArray() ? body.size() : body.path("totalItems").asLong(1);
    }

    private Map<String, Long> rowCounts() {
        Map<String, Long> rows = new TreeMap<>();
        for (String table : jdbc.queryForList("SELECT table_name FROM information_schema.tables "
                + "WHERE table_schema = 'public'", String.class)) {
            rows.put(table, count("\"" + table + "\""));
        }
        return rows;
    }

    /** Để ô tìm kiếm nào cũng có ít nhất một dòng: đơn, tiền, đánh giá, lịch thử, phiếu bảo trì, chat, nhật ký. */
    private void oneRowInEveryList(Account customer, Account admin) throws Exception {
        phone = customer.phone();
        product = product(100_000, 300_000);
        slug = jdbc.queryForObject("SELECT slug FROM products WHERE id = ?", String.class, product);
        Long item = item(product);
        item(product);
        placePaidOrder(customer, product, today().plusDays(1), today().plusDays(2), 1);
        long returned = insertOrder(customer.id(), "ONLINE", "COMPLETED", clock.instant().minus(9, ChronoUnit.DAYS),
                today().minusDays(8), today().minusDays(7), 200_000, 300_000);
        insertLine(returned, item, today().minusDays(8), today().minusDays(7), 200_000, false);
        post("/api/me/orders/" + returned + "/reviews", customer, Map.of("productId", product, "rating", 5))
                .expect(201);
        post("/api/me/chat/messages", customer, Map.of("content", "Chào shop")).expect(201);
        post("/api/staff/maintenance", admin, Map.of("itemId", item(product), "type", "CLEANING")).expect(201);
        jdbc.update("INSERT INTO fitting_appointments (user_id, store_id, fit_date, slot_hour, customer_name, "
                + "customer_phone) SELECT ?, min(id), ?, 15, 'Khách thử', '0971234567' FROM stores", customer.id(),
                today());
        // Khóa một tài khoản để nhật ký có dòng
        post("/api/admin/accounts/" + customer().id() + "/lock", admin, Map.of("reason", "thử khóa")).expect(200);
    }
}
