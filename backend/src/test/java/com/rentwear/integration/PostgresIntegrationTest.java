package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.config.TaskManagementConfigUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.rentwear.config.TimeConfig;
import com.rentwear.security.TokenService;
import com.rentwear.user.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Nền chung của integration test: cả app thật, gọi API qua MockMvc (đủ Spring Security, transaction, Flyway) với
 * PostgreSQL 17 trong Docker. Mọi class con dùng chung một context và một container. Không có Docker thì bỏ qua.
 * Không dọn DB giữa các test: mỗi test tự tạo sản phẩm, bộ đồ, khách riêng và chỉ kiểm dữ liệu của mình.
 * Class con không đặt @Transactional: request chạy ở luồng khác sẽ không thấy dữ liệu chưa commit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresIntegrationTest.Setup.class)
@Testcontainers(disabledWithoutDocker = true)
abstract class PostgresIntegrationTest {
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @TestConfiguration(proxyBeanMethods = false)
    static class Setup {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }

        /** Gỡ bộ xử lý @Scheduled mà @EnableScheduling đăng ký: không job nào tự chạy xen vào test. */
        @Bean
        static BeanDefinitionRegistryPostProcessor noScheduledJobs() {
            return registry -> registry
                    .removeBeanDefinition(TaskManagementConfigUtils.SCHEDULED_ANNOTATION_PROCESSOR_BEAN_NAME);
        }
    }

    /**
     * Giờ của app: bắt đầu từ 10:00 sáng hôm nay (giờ VN) rồi chạy tiếp như thường, nên test chạy sau giờ chốt nhận
     * trong ngày hay sát nửa đêm vẫn ra cùng kết quả. Test tua tới ngày khác bằng travel, hết test thì về lại.
     */
    static class TestClock extends Clock {
        private final Duration offset = Duration.between(Instant.now(),
                LocalDate.now(TimeConfig.VIETNAM).atTime(LocalTime.of(10, 0)).atZone(TimeConfig.VIETNAM));
        private volatile Duration travelled = Duration.ZERO;

        void travel(Duration duration) {
            travelled = travelled.plus(duration);
        }

        void reset() {
            travelled = Duration.ZERO;
        }

        @Override
        public Instant instant() {
            return Instant.now().plus(offset).plus(travelled);
        }

        @Override
        public ZoneId getZone() {
            return TimeConfig.VIETNAM;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }

    record Account(Long id, String name, String phone, String token) {
    }

    record Reply(int status, JsonNode body, byte[] bytes) {
        long id() {
            return body.path("id").asLong();
        }

        String code() {
            return body.path("code").asString();
        }

        Reply expect(int expected) {
            assertThat(status).as("%s", body).isEqualTo(expected);
            return this;
        }
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected TestClock clock;
    @Autowired
    private TokenService tokens;
    @Autowired
    private UserRepository users;
    @Value("${app.vnpay.hash-secret}")
    private String vnpaySecret;

    @AfterEach
    void backToToday() {
        clock.reset();
    }

    protected LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Số không trùng trong cả lần chạy, để đặt tên, email, mã tem. */
    protected static int next() {
        return SEQUENCE.incrementAndGet();
    }

    // ---------- Dữ liệu riêng của từng test ----------

    protected Account customer() {
        return account("CUSTOMER", "Khách");
    }

    protected Account staff() {
        return account("STAFF", "Nhân viên");
    }

    protected Account admin() {
        return account("ADMIN", "Quản trị");
    }

    /** Token lấy thẳng từ TokenService, không gọi API đăng nhập (có giới hạn số lần theo IP). */
    private Account account(String role, String title) {
        int n = next();
        String name = title + " số" + n + "x";
        String phone = "097%07d".formatted(n);
        Long id = jdbc.queryForObject("INSERT INTO users (email, password_hash, full_name, phone, role) "
                + "VALUES (?, 'x', ?, ?, ?) RETURNING id", Long.class, "it" + n + "@rentwear.test", name, phone, role);
        return new Account(id, name, phone, tokens.createToken(users.findById(id).orElseThrow()));
    }

    protected Long product(long pricePerDay, long deposit) {
        int n = next();
        return jdbc.queryForObject("INSERT INTO products (category_id, name, slug, price_per_day, deposit_amount) "
                + "VALUES ((SELECT min(id) FROM categories), ?, ?, ?, ?) RETURNING id", Long.class,
                "Áo thử số" + n + "x", "it-" + n, pricePerDay, deposit);
    }

    /** Một bộ size M, sẵn sàng cho thuê. */
    protected Long item(Long productId) {
        return item(productId, "M", "AVAILABLE");
    }

    protected Long item(Long productId, String size, String status) {
        return jdbc.queryForObject("INSERT INTO product_items (product_id, code, size, status) VALUES (?, ?, ?, ?) "
                + "RETURNING id", Long.class, productId, "IT-" + next(), size, status);
    }

    /** Đơn chèn thẳng vào DB, không qua luật đặt thuê: đơn cũ, đơn quá hạn. */
    protected long insertOrder(Long userId, String channel, String status, Instant createdAt, LocalDate start,
            LocalDate end, long rentalFee, long deposit) {
        Timestamp at = Timestamp.from(createdAt);
        return jdbc.queryForObject("INSERT INTO rental_orders (user_id, store_id, channel, status, customer_name, "
                + "customer_phone, start_date, end_date, rental_days, rental_fee, deposit_amount, total_amount, "
                + "created_at, updated_at) SELECT id, (SELECT min(id) FROM stores), ?, ?, full_name, phone, ?, ?, ?, "
                + "?, ?, ?, ?, ? FROM users WHERE id = ? RETURNING id", Long.class, channel, status, start, end,
                ChronoUnit.DAYS.between(start, end) + 1, rentalFee, deposit, rentalFee + deposit, at, at, userId);
    }

    /** Dòng đơn của một bộ; active: đang giữ lịch. */
    protected long insertLine(long order, Long item, LocalDate start, LocalDate end, long rentalFee, boolean active) {
        return jdbc.queryForObject("INSERT INTO rental_order_items (order_id, product_id, product_item_id, "
                + "product_name, size, price_per_day, deposit_amount, rental_fee, start_date, end_date, active) "
                + "SELECT ?, p.id, i.id, p.name, i.size, p.price_per_day, p.deposit_amount, ?, ?, ?, ? "
                + "FROM product_items i JOIN products p ON p.id = i.product_id WHERE i.id = ? RETURNING id",
                Long.class, order, rentalFee, start, end, active, item);
    }

    protected void insertPayment(long order, String type, String purpose, String status, long amount, Instant at) {
        jdbc.update("INSERT INTO payments (order_id, type, purpose, method, status, amount, paid_at, created_at) "
                + "VALUES (?, ?, ?, 'CASH', ?, ?, ?, ?)", order, type, purpose, status, amount,
                "PAID".equals(status) ? Timestamp.from(at) : null, Timestamp.from(at));
    }

    protected long count(String sql, Object... args) {
        return jdbc.queryForObject("SELECT count(*) FROM " + sql, Long.class, args);
    }

    protected Map<String, Object> order(Long id) {
        return jdbc.queryForMap("SELECT * FROM rental_orders WHERE id = ?", id);
    }

    protected String status(Long orderId) {
        return (String) order(orderId).get("status");
    }

    /** Các khoản tiền của đơn dạng "CHARGE RENTAL PAID 1200000", theo thứ tự tạo. */
    protected List<String> payments(Long orderId) {
        return jdbc.queryForList("SELECT concat_ws(' ', type, purpose, status, amount) FROM payments "
                + "WHERE order_id = ? ORDER BY id", String.class, orderId);
    }

    // ---------- Gọi API ----------

    protected Reply get(String path, Account as, String... params) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get(path);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return send(request, as);
    }

    protected Reply post(String path, Account as, Object body) throws Exception {
        return call(HttpMethod.POST, path, as, body);
    }

    protected Reply call(HttpMethod method, String path, Account as, Object body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(request, as);
    }

    /** POST /api/auth/**: các API này đếm số lần theo IP, nên mỗi lần gọi từ một IP khác. */
    protected Reply postFromNewIp(String path, Object body) throws Exception {
        int n = next();
        return send(MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).with(request -> {
                    request.setRemoteAddr("10.23." + n / 250 + "." + (n % 250 + 1));
                    return request;
                }), null);
    }

    protected Reply send(MockHttpServletRequestBuilder request, Account as) throws Exception {
        if (as != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + as.token());
        }
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
        boolean isJson = response.getContentType() != null && response.getContentType().contains("json");
        return new Reply(response.getStatus(), isJson ? json.readTree(response.getContentAsByteArray())
                : json.createObjectNode(), response.getContentAsByteArray());
    }

    /** Thêm vào giỏ, trả id món. */
    protected long addToCart(Account customer, Long productId, LocalDate start, LocalDate end, int quantity)
            throws Exception {
        return post("/api/me/cart", customer, Map.of("productId", productId, "size", "M", "startDate", start,
                "endDate", end, "quantity", quantity)).expect(201).id();
    }

    protected Reply checkout(Account customer, long cartItemId, String voucherCode) throws Exception {
        Map<String, Object> body = new TreeMap<>(Map.of("cartItemIds", List.of(cartItemId),
                "customerName", customer.name(), "customerPhone", customer.phone()));
        if (voucherCode != null) {
            body.put("voucherCode", voucherCode);
        }
        return post("/api/me/orders", customer, body);
    }

    /** Đơn mới chờ thanh toán. */
    protected long placeOrder(Account customer, Long productId, LocalDate start, LocalDate end, int quantity)
            throws Exception {
        return checkout(customer, addToCart(customer, productId, start, end, quantity), null).expect(201).id();
    }

    protected long placePaidOrder(Account customer, Long productId, LocalDate start, LocalDate end, int quantity)
            throws Exception {
        long id = placeOrder(customer, productId, start, end, quantity);
        assertThat(ipn(paidCallback(paymentLink(customer, id)))).isEqualTo("00");
        return id;
    }

    protected void pickUp(Account staff, long orderId) throws Exception {
        post("/api/staff/orders/" + orderId + "/pickup", staff, Map.of("identityChecked", true)).expect(200);
    }

    // ---------- VNPay giả ----------

    protected String paymentLink(Account customer, long orderId) throws Exception {
        return post("/api/me/orders/" + orderId + "/payment", customer, null).expect(200)
                .body().path("checkoutUrl").asString();
    }

    /** Tham số VNPay gửi về khi khách trả thành công link này. Tự ký theo tài liệu VNPay, không dùng VnPaySigner. */
    protected Map<String, String> paidCallback(String checkoutUrl) throws Exception {
        Map<String, String> link = Stream.of(URI.create(checkoutUrl).getRawQuery().split("&"))
                .map(p -> p.split("=", 2)).collect(Collectors.toMap(p -> p[0], p -> p[1]));
        Map<String, String> params = new TreeMap<>(Map.of(
                "vnp_TmnCode", link.get("vnp_TmnCode"),
                "vnp_TxnRef", link.get("vnp_TxnRef"),
                "vnp_Amount", link.get("vnp_Amount"),
                "vnp_OrderInfo", "Thanh toan don thue",
                "vnp_BankCode", "NCB",
                "vnp_ResponseCode", "00",
                "vnp_TransactionStatus", "00",
                "vnp_TransactionNo", "1400" + next()));
        return sign(params);
    }

    /** Ký (hoặc ký lại) bằng khóa thật của app trong test. */
    protected Map<String, String> sign(Map<String, String> unsigned) throws Exception {
        Map<String, String> params = new TreeMap<>(unsigned);
        params.remove("vnp_SecureHash");
        String data = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(vnpaySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        params.put("vnp_SecureHash", HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8))));
        return params;
    }

    /** Gửi IPN, trả RspCode. */
    protected String ipn(Map<String, String> params) throws Exception {
        String[] pairs = params.entrySet().stream().flatMap(e -> Stream.of(e.getKey(), e.getValue()))
                .toArray(String[]::new);
        return get("/api/payments/vnpay/ipn", null, pairs).expect(200).body().path("RspCode").asString();
    }

    // ---------- Nhiều luồng ----------

    /** Mỗi việc một luồng, mọi luồng sẵn sàng rồi mới cùng xuất phát. Kết quả theo thứ tự truyền vào. */
    @SafeVarargs
    protected static <T> List<T> together(Callable<T>... tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(tasks.length);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.length)) {
            List<Future<T>> futures = Stream.of(tasks).map(task -> pool.submit(() -> {
                ready.countDown();
                start.await();
                return task.call();
            })).toList();
            ready.await();
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        }
    }
}
