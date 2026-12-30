package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import tools.jackson.databind.JsonNode;

/** Dữ liệu gửi lên bị sửa: tiền VNPay, giá, mã script, file giả, body hỏng. */
class TamperedInputIntegrationTest extends PostgresIntegrationTest {
    private static final String SCRIPT = "<script>alert('xss')</script><img src=x onerror=\"alert(1)\"> & \"nháy\"";

    // ---------- 5. IPN của VNPay ----------

    /** VnPayControllerTest kiểm mã trả lời với DB giả; ở đây kiểm đơn và khoản tiền trong PostgreSQL không đổi. */
    @Test
    void ipn_badSignature_wrongAmount_unknownOrder_orderUnchanged() throws Exception {
        Account customer = customer();
        long order = orderOf500k(customer);
        Map<String, String> valid = paidCallback(paymentLink(customer, order));
        Map<String, Object> before = order(order);

        // Sai chữ ký: 97
        String hash = valid.get("vnp_SecureHash");
        String flipped = (hash.charAt(0) == 'a' ? 'b' : 'a') + hash.substring(1);
        for (Map<String, String> forged : List.of(with(valid, "vnp_SecureHash", flipped),
                with(valid, "vnp_SecureHash", ""), with(valid, "vnp_SecureHash", null),
                with(valid, "vnp_Amount", "100"), with(valid, "vnp_TxnRef", "1"),
                with(valid, "vnp_BankCode", "VCB"))) {
            assertThat(ipn(forged)).as("%s", forged).isEqualTo("97");
            assertThat(returnUrl(forged)).as("%s", forged).endsWith("/account/rentals");
        }
        // Chữ ký đúng nhưng số tiền khác khoản phải trả: 04. Mã không có: 01
        assertThat(ipn(sign(with(valid, "vnp_Amount", "100")))).isEqualTo("04");
        assertThat(ipn(sign(with(valid, "vnp_Amount", "50000001")))).isEqualTo("04");
        assertThat(ipn(sign(with(valid, "vnp_TxnRef", "999999999")))).isEqualTo("01");

        assertThat(order(order)).isEqualTo(before).containsEntry("status", "PENDING_PAYMENT");
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PENDING 500000");
        assertThat(count("order_events WHERE order_id = ? AND type = 'PAID'", order)).isZero();
        // Bản gốc chưa sửa thì được nhận
        assertThat(ipn(valid)).isEqualTo("00");
        assertThat(status(order)).isEqualTo("CONFIRMED");
        assertThat(returnUrl(valid)).endsWith("/payment/" + order + "/result");
    }

    private static Map<String, String> with(Map<String, String> params, String name, String value) {
        Map<String, String> changed = new TreeMap<>(params);
        if (value == null) {
            changed.remove(name);
        } else {
            changed.put(name, value);
        }
        return changed;
    }

    private String returnUrl(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/payments/vnpay/return");
        params.forEach(request::param);
        return mockMvc.perform(request).andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
    }

    // ---------- 9. Mã script ----------

    @Test
    void scriptInChatReviewAndOrderNote_returnedAsPlainJsonText() throws Exception {
        Account customer = customer();
        Account staff = staff();
        Long product = product(100_000, 300_000);
        item(product);
        String slug = jdbc.queryForObject("SELECT slug FROM products WHERE id = ?", String.class, product);

        assertThat(post("/api/me/chat/messages", customer, Map.of("content", SCRIPT)).expect(201).body()
                .path("content").asString()).isEqualTo(SCRIPT);
        Long conversation = jdbc.queryForObject("SELECT id FROM chat_conversations WHERE customer_id = ?", Long.class,
                customer.id());
        assertThat(json("/api/staff/chats/" + conversation, staff).path("messages").get(0).path("content").asString())
                .isEqualTo(SCRIPT);

        long cart = addToCart(customer, product, today().plusDays(5), today().plusDays(6), 1);
        long order = post("/api/me/orders", customer, Map.of("cartItemIds", List.of(cart), "customerName",
                customer.name(), "customerPhone", customer.phone(), "note", SCRIPT)).expect(201).id();
        assertThat(json("/api/me/orders/" + order, customer).path("note").asString()).isEqualTo(SCRIPT);
        assertThat(json("/api/staff/orders/" + order, staff).path("note").asString()).isEqualTo(SCRIPT);

        long returned = insertOrder(customer.id(), "ONLINE", "COMPLETED", clock.instant().minus(9, ChronoUnit.DAYS),
                today().minusDays(8), today().minusDays(7), 200_000, 300_000);
        insertLine(returned, item(product), today().minusDays(8), today().minusDays(7), 200_000, false);
        post("/api/me/orders/" + returned + "/reviews", customer, Map.of("productId", product, "rating", 5,
                "content", SCRIPT)).expect(201);
        assertThat(json("/api/products/" + slug + "/reviews", null).path("items").get(0).path("content").asString())
                .isEqualTo(SCRIPT);
    }

    /** Chặn ký tự 0 không được chặn nhầm chữ có dấu, emoji, xuống dòng, hay chữ "\\u0000" do khách tự gõ. */
    @Test
    void vietnameseEmojiAndNewlines_acceptedUnchanged() throws Exception {
        Account customer = customer();
        Account staff = staff();
        Long product = product(100_000, 300_000);
        item(product);
        String name = "Áo dài gấm đỏ thẫm 👘 số" + next() + "x";
        jdbc.update("UPDATE products SET name = ? WHERE id = ?", name, product);
        String text = "Chào shop 👋🏽\nMình cần cỡ vừa, trả đúng hẹn\r\n\tcảm ơn ạ \\u0000 hết";

        for (Reply found : List.of(get("/api/products/search", null, "q", name).expect(200),
                get("/api/staff/products", staff, "q", name).expect(200))) {
            assertThat(found.body().path("totalItems").asInt()).isEqualTo(1);
            assertThat(found.body().path("items").get(0).path("name").asString()).isEqualTo(name);
        }
        assertThat(post("/api/me/chat/messages", customer, Map.of("content", text)).expect(201).body()
                .path("content").asString()).isEqualTo(text);
        long cart = addToCart(customer, product, today().plusDays(5), today().plusDays(6), 1);
        long order = post("/api/me/orders", customer, Map.of("cartItemIds", List.of(cart), "customerName",
                "Nguyễn Thị Ánh 🌸", "customerPhone", customer.phone(), "note", text)).expect(201).id();
        assertThat(order(order)).containsEntry("note", text).containsEntry("customer_name", "Nguyễn Thị Ánh 🌸");
    }

    /** Body JSON của API; trình duyệt mở thẳng link cũng không được coi là HTML. */
    private JsonNode json(String path, Account as) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get(path).accept(MediaType.TEXT_HTML,
                MediaType.ALL);
        if (as != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + as.token());
        }
        var response = mockMvc.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(MediaType.parseMediaType(response.getContentType()).isCompatibleWith(MediaType.APPLICATION_JSON))
                .as(response.getContentType()).isTrue();
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        return json.readTree(response.getContentAsByteArray());
    }

    /** React tự đổi ký tự đặc biệt khi hiện chữ; chỉ các lối tắt này mới chèn thẳng HTML hay chạy chuỗi như code. */
    @Test
    void frontend_neverInsertsRawHtml() throws Exception {
        Path src = Path.of("..", "frontend", "src");
        Pattern raw = Pattern.compile("dangerouslySetInnerHTML|innerHTML|outerHTML|insertAdjacentHTML|document\\.write"
                + "|srcdoc|\\beval\\(|new Function\\(", Pattern.CASE_INSENSITIVE);
        List<Path> code;
        try (Stream<Path> files = Files.walk(src)) {
            code = files.filter(f -> f.toString().matches(".*\\.(jsx?|tsx?|html)")).toList();
        }
        assertThat(code).as("có quét đúng thư mục").hasSizeGreaterThan(50);
        for (Path file : code) {
            assertThat(raw.matcher(Files.readString(file)).find()).as("%s", file).isFalse();
        }
    }

    // ---------- 11. File ----------

    /**
     * Server không nhận file: ảnh đi thẳng từ trình duyệt lên Cloudinary, server chỉ cấp chữ ký. Gửi file cho API sản
     * phẩm, ảnh đều bị từ chối, không có gì được lưu. Test này không kiểm được bước trình duyệt gửi file đi.
     */
    @Test
    void uploadDisguisedOrHugeFile_rejected_nothingSaved() throws Exception {
        Account staff = staff();
        Long product = product(100_000, 0);
        byte[] huge = new byte[6 * 1024 * 1024];
        for (MockMultipartFile file : List.of(
                new MockMultipartFile("file", "anh.jpg", "image/jpeg", "<html><script>alert(1)</script>".getBytes()),
                new MockMultipartFile("file", "anh.jpg", "image/jpeg",
                        "<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>".getBytes()),
                new MockMultipartFile("file", "to.jpg", "image/jpeg", huge))) {
            for (String target : List.of("POST /api/staff/media/signature",
                    "PUT /api/staff/products/" + product + "/media", "POST /api/staff/products")) {
                String[] t = target.split(" ");
                var request = MockMvcRequestBuilders.multipart(HttpMethod.valueOf(t[0]), t[1]).file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staff.token());
                var response = mockMvc.perform(request).andReturn().getResponse();
                assertThat(response.getStatus()).as(target).isEqualTo(415);
                assertThat(response.getContentAsString()).doesNotContain("signature", "cloudinary");
            }
        }
        assertThat(count("product_media WHERE product_id = ?", product)).isZero();
    }

    @Test
    void uploadSignature_onlyForImageOrVideo_andLinksOnlyHttp() throws Exception {
        Account staff = staff();
        Long product = product(100_000, 0);
        for (String type : List.of("raw", "auto", "html", "image/svg+xml", "image/../raw", "IMAGE")) {
            Reply reply = post("/api/staff/media/signature", staff, Map.of("productId", product, "resourceType", type));
            assertThat(reply.status()).as(type).isEqualTo(400);
            assertThat(reply.code()).isEqualTo("VALIDATION_ERROR");
        }
        for (String url : List.of("javascript:alert(1)", "data:image/svg+xml;base64,PHN2Zy8+", "data:text/html,x",
                "file:///etc/passwd", "//evil.test/a.jpg")) {
            Reply reply = call(HttpMethod.PUT, "/api/staff/products/" + product + "/media", staff,
                    Map.of("media", List.of(Map.of("type", "IMAGE", "url", url))));
            assertThat(reply.status()).as(url).isEqualTo(400);
        }
        assertThat(count("product_media WHERE product_id = ?", product)).isZero();
    }

    // ---------- 12. Giá ----------

    @Test
    void forgedPrices_ignored_serverCalculates() throws Exception {
        Account customer = customer();
        Account other = customer();
        Long product = product(100_000, 300_000);
        item(product);
        LocalDate start = today().plusDays(1);
        Map<String, Object> forged = new TreeMap<>(Map.of("pricePerDay", 1, "rentalFee", 1, "depositAmount", 0,
                "deposit", 0, "discountAmount", 499_999, "totalAmount", 1, "amount", 1, "fee", 0));

        Map<String, Object> cart = new TreeMap<>(forged);
        cart.putAll(Map.of("productId", product, "size", "M", "startDate", start, "endDate", start.plusDays(1),
                "quantity", 1));
        long cartItem = post("/api/me/cart", customer, cart).expect(201).id();
        Map<String, Object> checkout = new TreeMap<>(forged);
        checkout.putAll(Map.of("cartItemIds", List.of(cartItem), "customerName", customer.name(), "customerPhone",
                customer.phone(), "status", "CONFIRMED", "paidAt", "2026-01-01T00:00:00Z", "userId", other.id()));
        checkout.put("items", List.of(Map.of("productId", product, "pricePerDay", 1, "depositAmount", 0)));
        JsonNode created = post("/api/me/orders", customer, checkout).expect(201).body();
        long order = created.path("id").asLong();

        // 2 ngày × 100.000 + cọc 300.000
        assertThat(created.path("totalAmount").asLong()).isEqualTo(500_000);
        assertThat(order(order)).containsEntry("user_id", customer.id()).containsEntry("status", "PENDING_PAYMENT")
                .containsEntry("rental_fee", 200_000L).containsEntry("deposit_amount", 300_000L)
                .containsEntry("discount_amount", 0L).containsEntry("total_amount", 500_000L)
                .containsEntry("paid_at", null);
        assertThat(count("rental_order_items WHERE order_id = ? AND price_per_day = 100000 "
                + "AND deposit_amount = 300000 AND rental_fee = 200000", order)).isEqualTo(1);

        String link = post("/api/me/orders/" + order + "/payment", customer, forged).expect(200).body()
                .path("checkoutUrl").asString();
        assertThat(link).contains("vnp_Amount=50000000&");
        assertThat(ipn(paidCallback(link))).isEqualTo("00");

        // Gia hạn thêm một ngày: 100.000, không phải 0
        clock.travel(Duration.ofDays(1));
        pickUp(staff(), order);
        Map<String, Object> extension = new TreeMap<>(forged);
        extension.put("newEndDate", start.plusDays(2));
        post("/api/me/orders/" + order + "/extensions", customer, extension).expect(201);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000", "CHARGE EXTENSION PENDING 100000");
    }

    // ---------- 13. Lỗi không lộ chi tiết ----------

    /** Đổi tên một bảng để câu SQL thật bị lỗi, rồi đổi lại. */
    @Test
    void databaseError_500_withoutSqlOrStackTrace() throws Exception {
        Account customer = customer();
        get("/api/me/wishlist", customer).expect(200);
        MvcResult result;
        jdbc.execute("ALTER TABLE wishlist_items RENAME TO wishlist_items_off");
        try {
            result = mockMvc.perform(MockMvcRequestBuilders.get("/api/me/wishlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token())).andReturn();
        } finally {
            jdbc.execute("ALTER TABLE wishlist_items_off RENAME TO wishlist_items");
        }

        assertThat(result.getResolvedException()).as("lỗi gốc có tên bảng và câu SQL").rootCause()
                .hasMessageContaining("wishlist_items");
        assertThat(result.getResponse().getStatus()).isEqualTo(500);
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("{\"code\":\"INTERNAL_ERROR\",\"message\":\"Lỗi hệ thống, vui lòng thử lại sau\"}");
    }

    @Test
    void brokenRequest_4xx_withoutTechnicalDetails() throws Exception {
        Account customer = customer();
        Account staff = staff();
        for (String body : List.of("{\"cartItemIds\": [1", "không phải JSON", "{\"cartItemIds\": \"abc\"}",
                "{\"cartItemIds\": [{\"a\": 1}]}", "[]", "", "null", "[".repeat(5000))) {
            Reply reply = send(MockMvcRequestBuilders.post("/api/me/orders").contentType(MediaType.APPLICATION_JSON)
                    .content(body), customer);
            assertThat(reply.status()).as(body).isEqualTo(400);
            assertClean(reply);
        }
        assertClean(get("/api/me/orders/abc", customer).expect(400));
        assertClean(get("/api/staff/items", staff, "status", "SAI").expect(400));
        assertClean(get("/api/staff/orders", staff, "from", "hôm qua").expect(400));
        assertClean(get("/api/khong-co", staff).expect(404));
        assertClean(call(HttpMethod.DELETE, "/api/me/orders", customer, null).expect(405));
    }

    /** BUG-D23-2: trước đây rơi vào lỗi 500. */
    @Test
    void wrongContentType_415() throws Exception {
        Account customer = customer();
        for (String type : new String[] {"text/plain", "application/x-www-form-urlencoded", "application/xml", null}) {
            MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post("/api/me/orders")
                    .content("{\"cartItemIds\":[1]}");
            Reply reply = send(type == null ? request : request.contentType(type), customer);
            assertThat(reply.status()).as(type).isEqualTo(415);
            assertThat(reply.code()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
            assertClean(reply);
        }
    }

    private static void assertClean(Reply reply) {
        assertThat(reply.body().propertyNames()).as("%s", reply.body()).containsExactlyInAnyOrder("code", "message");
        assertThat(new String(reply.bytes(), StandardCharsets.UTF_8)).doesNotContainIgnoringCase("exception",
                "com.rentwear", "org.", "java", "jackson", "hibernate", "select ", "rental_orders", "at line");
    }

    /** 1 bộ, 2 ngày: 2 × 100.000 + cọc 300.000. */
    private long orderOf500k(Account customer) throws Exception {
        Long product = product(100_000, 300_000);
        item(product);
        return placeOrder(customer, product, today().plusDays(5), today().plusDays(6), 1);
    }
}
