package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import com.rentwear.config.TimeConfig;

import tools.jackson.databind.JsonNode;

/** Dashboard và báo cáo Excel, so với số tính tay. */
class ReportQueriesIntegrationTest extends PostgresIntegrationTest {
    // Tháng 3/2020: trước mọi dữ liệu mẫu và mọi test khác, số liệu cả cửa hàng trong khoảng này chỉ do test này tạo
    private static final String FROM = "2020-03-01";
    private static final String TO = "2020-03-14";

    /**
     * A: đặt online 02/3, thuê 03–04/3, 300.000 giảm 50.000, cọc 500.000; trả 06/3, phí trễ 20.000, hư 30.000,
     *    hoàn cọc 450.000
     * B: tại quầy 23:59:59 ngày 14/3 (cuối khoảng), thuê 14–17/3, 400.000, cọc 100.000
     * C: đặt 05/3, đã trả 300.000, hủy 06/3, phí hủy 15.000, khoản hoàn còn chờ (chưa tính vào dòng tiền)
     * D: đặt 07/3, không tới nhận, hủy 10/3, phí 100.000
     * E: đặt 08/3, hết hạn thanh toán
     * F: đặt và giao 23:59:59 ngày 29/2 (trước khoảng), 100.000, trả 01/3 với phí hư 5.000 (trong khoảng)
     */
    @Test
    void adminDashboardAndExcel_matchHandCalculatedNumbers() throws Exception {
        Account admin = admin();
        Long customer = customer().id();
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", at("2020-03-05T09:00"), customer);
        Long productA = product(150_000, 500_000);
        Long productB = product(100_000, 100_000);
        long a = order(customer, "ONLINE", "COMPLETED", "2020-03-02T10:00", "2020-03-03", "2020-03-04", 300_000,
                500_000);
        jdbc.update("UPDATE rental_orders SET voucher_code = 'CU50', discount_amount = 50000, total_amount = 750000, "
                + "picked_up_at = ? WHERE id = ?", at("2020-03-03T09:00"), a);
        returned(line(a, productA, "2020-03-03", "2020-03-04", 300_000), "2020-03-06T09:00", 20_000, 30_000);
        insertPayment(a, "CHARGE", "RENTAL", "PAID", 750_000, instant("2020-03-02T10:05"));
        insertPayment(a, "REFUND", "DEPOSIT_REFUND", "PAID", 450_000, instant("2020-03-06T09:05"));

        long b = order(customer, "WALK_IN", "COMPLETED", "2020-03-14T23:59:59", "2020-03-14", "2020-03-17", 400_000,
                100_000);
        jdbc.update("UPDATE rental_orders SET picked_up_at = created_at WHERE id = ?", b);
        returned(line(b, productB, "2020-03-14", "2020-03-17", 400_000), "2020-03-17T09:00", 0, 0);
        insertPayment(b, "CHARGE", "RENTAL", "PAID", 500_000, instant("2020-03-14T23:59:59"));

        long c = order(customer, "ONLINE", "CANCELLED", "2020-03-05T10:00", "2020-03-10", "2020-03-11", 200_000,
                100_000);
        cancelled(c, "2020-03-06T10:00", 15_000);
        line(c, productB, "2020-03-10", "2020-03-11", 200_000);
        insertPayment(c, "CHARGE", "RENTAL", "PAID", 300_000, instant("2020-03-05T10:05"));
        insertPayment(c, "REFUND", "CANCEL_REFUND", "PENDING", 285_000, instant("2020-03-06T10:00"));

        long d = order(customer, "ONLINE", "CANCELLED", "2020-03-07T10:00", "2020-03-08", "2020-03-09", 100_000, 0);
        cancelled(d, "2020-03-10T00:05", 100_000);
        jdbc.update("INSERT INTO order_events (order_id, type, message, created_at) VALUES (?, 'NO_SHOW', 'x', ?)", d,
                at("2020-03-10T00:05"));
        order(customer, "ONLINE", "EXPIRED", "2020-03-08T10:00", "2020-03-20", "2020-03-20", 100_000, 0);

        long f = order(customer, "ONLINE", "COMPLETED", "2020-02-29T23:59:59", "2020-02-29", "2020-03-01", 100_000, 0);
        jdbc.update("UPDATE rental_orders SET picked_up_at = created_at WHERE id = ?", f);
        returned(line(f, productB, "2020-02-29", "2020-03-01", 100_000), "2020-03-01T00:00", 0, 5_000);

        JsonNode dto = get("/api/admin/dashboard", admin, "from", FROM, "to", TO).expect(200).body();

        // Tiền thuê: A 250.000 + B 400.000. Phí hư: A 30.000 + F 5.000. Phí hủy: C 15.000 + D 100.000
        assertThat(numbers(dto.path("revenue"), "rental", "lateFees", "damageFees", "cancelFees", "total"))
                .containsExactly(650_000L, 20_000L, 35_000L, 115_000L, 820_000L);
        assertThat(dto.path("previousRevenueTotal").asLong()).as("đơn F, 16/2–29/2").isEqualTo(100_000);
        assertThat(dto.path("cashFlow").size()).as("đủ 14 ngày").isEqualTo(14);
        assertThat(sum(dto.path("cashFlow"), "in")).isEqualTo(1_550_000); // A 750.000 + B 500.000 + C 300.000
        assertThat(sum(dto.path("cashFlow"), "out")).isEqualTo(450_000);
        assertThat(dto.path("cashFlow").get(13).path("in").asLong()).as("ngày cuối").isEqualTo(500_000);
        assertThat(numbers(dto.path("ordersByStatus"), "COMPLETED", "CANCELLED", "EXPIRED", "CONFIRMED"))
                .containsExactly(2L, 2L, 1L, 0L);
        assertThat(numbers(dto.path("ordersByChannel"), "ONLINE", "WALK_IN")).containsExactly(4L, 1L);
        assertThat(StreamSupport.stream(dto.path("topProducts").spliterator(), false)
                .map(p -> p.path("productId").asLong() + ":" + p.path("itemsRented").asLong() + ":"
                        + p.path("rentalRevenue").asLong()))
                .containsExactly(productB + ":1:400000", productA + ":1:250000");
        // A 2 ngày + B 1 ngày (14/3) + F 1 ngày (01/3); đơn hủy, hết hạn không tính
        assertThat(dto.path("utilization").path("bookedItemDays").asLong()).isEqualTo(4);
        assertThat(dto.path("utilization").path("availableItemDays").asLong())
                .isEqualTo(count("product_items WHERE status <> 'RETIRED'") * 14);
        assertThat(dto.path("noShowRate").asDouble()).as("D / (A + B + D)").isEqualTo(33.3);
        assertThat(dto.path("avgRentalDays").asDouble()).as("(2 + 4) / 2").isEqualTo(3.0);
        assertThat(dto.path("newCustomers").asLong()).isEqualTo(1);
        assertThat(StreamSupport.stream(dto.path("jobs").spliterator(), false)
                .map(j -> j.path("lastStatus").asString())).as("SQL của mọi job chạy được")
                .hasSize(8).containsOnly("OK");

        Map<String, List<Row>> sheets = excel(admin);
        assertThat(sheets.keySet()).containsExactly("Tổng quan", "Doanh thu theo ngày", "Đơn thuê", "Thu chi");
        // Tiền thuê, phí trễ, phí hư, phí hủy, tổng, thu, chi, chênh lệch: cùng số với dashboard
        assertThat(IntStream.rangeClosed(1, 8).mapToObj(col -> money(sheets.get("Tổng quan").get(1), col)))
                .containsExactly(650_000L, 20_000L, 35_000L, 115_000L, 820_000L, 1_550_000L, -450_000L, 1_100_000L);
        List<Row> days = sheets.get("Doanh thu theo ngày");
        assertThat(days).as("tiêu đề, 14 ngày, dòng tổng").hasSize(16);
        assertThat(money(days.get(1), 5)).as("01/3: phí hư của F").isEqualTo(5_000);
        assertThat(money(days.get(15), 5)).isEqualTo(820_000);
        assertThat(sheets.get("Đơn thuê")).as("tiêu đề + A, C, D, E, B").hasSize(6);
        assertThat(sheets.get("Thu chi")).as("tiêu đề + 3 khoản thu, 1 khoản chi").hasSize(5);
    }

    @Test
    void adminDashboardAndExcel_everyDateFilter() throws Exception {
        Account admin = admin();
        String today = today().toString();
        for (String[] range : new String[][] {{}, {"from", today}, {"to", today}, {"from", today, "to", today},
                {"from", today().minusDays(365).toString(), "to", today}}) {
            JsonNode dto = get("/api/admin/dashboard", admin, range).expect(200).body();
            LocalDate from = LocalDate.parse(dto.path("from").asString());
            LocalDate to = LocalDate.parse(dto.path("to").asString());
            assertThat(dto.path("cashFlow").size()).isEqualTo((int) (to.toEpochDay() - from.toEpochDay()) + 1);
            get("/api/admin/reports/export", admin, "from", from.toString(), "to", to.toString()).expect(200);
        }
        String yesterday = today().minusDays(1).toString();
        for (String[] range : new String[][] {{"from", today, "to", yesterday},
                {"from", today().minusDays(366).toString(), "to", today}}) {
            get("/api/admin/dashboard", admin, range).expect(400);
            get("/api/admin/reports/export", admin, range).expect(400);
        }
        get("/api/admin/reports/export", admin).expect(400);
    }

    /** Số đếm tính cả cửa hàng, nên so với trước khi thêm dữ liệu. */
    @Test
    void staffDashboard_countsEachListOnce() throws Exception {
        Account staff = staff();
        JsonNode before = get("/api/staff/dashboard", staff).expect(200).body().path("counts");
        LocalDate today = today();
        Long customer = customer().id();
        insert(customer, "CONFIRMED", today, today.plusDays(1), "paid_at = created_at");
        insert(customer, "PICKED_UP", today.minusDays(1), today, "picked_up_at = created_at");
        insert(customer, "PICKED_UP", today.minusDays(3), today.minusDays(1), "picked_up_at = created_at");
        insert(customer, "PICKED_UP", today, today.plusDays(1), "picked_up_at = created_at");
        insert(customer, "PENDING_PAYMENT", today.plusDays(5), today.plusDays(5),
                "hold_expires_at = created_at + interval '1 hour'");
        insert(customer, "CONFIRMED", today.plusDays(5), today.plusDays(5), "pay_on_pickup = true");
        for (String type : List.of("CLEANING", "REPAIR")) {
            jdbc.update("INSERT INTO maintenance_tickets (product_item_id, type, due_date) VALUES (?, ?, ?)",
                    item(product(100_000, 0), "M", type), type, today.minusDays(1));
        }

        JsonNode after = get("/api/staff/dashboard", staff).expect(200).body().path("counts");

        Map<String, Long> added = new LinkedHashMap<>();
        after.propertyNames().forEach(f -> added.put(f, after.path(f).asLong() - before.path(f).asLong()));
        assertThat(added).isEqualTo(Map.of("pickupsToday", 1L, "returnsToday", 1L, "overdue", 1L, "dueSoon", 1L,
                "pendingPayment", 1L, "codUnpaid", 1L, "cleaningOpen", 1L, "repairOpen", 1L, "maintenanceOverdue", 2L));
    }

    private void insert(Long customer, String status, LocalDate start, LocalDate end, String set) {
        long id = insertOrder(customer, "ONLINE", status, clock.instant(), start, end, 100_000, 0);
        jdbc.update("UPDATE rental_orders SET " + set + " WHERE id = ?", id);
    }

    // ---------- Đơn tháng 3/2020, giờ Việt Nam ----------

    private static Instant instant(String vietnamTime) {
        return LocalDateTime.parse(vietnamTime).atZone(TimeConfig.VIETNAM).toInstant();
    }

    private static Timestamp at(String vietnamTime) {
        return Timestamp.from(instant(vietnamTime));
    }

    private long order(Long customer, String channel, String status, String createdAt, String start, String end,
            long fee, long deposit) {
        return insertOrder(customer, channel, status, instant(createdAt), LocalDate.parse(start), LocalDate.parse(end),
                fee, deposit);
    }

    private long line(long order, Long product, String start, String end, long fee) {
        return insertLine(order, item(product), LocalDate.parse(start), LocalDate.parse(end), fee, false);
    }

    private void returned(long line, String at, long lateFee, long damageFee) {
        jdbc.update("UPDATE rental_order_items SET returned_at = ?, late_fee = ?, damage_fee = ? WHERE id = ?", at(at),
                lateFee, damageFee, line);
    }

    private void cancelled(long order, String at, long fee) {
        jdbc.update("UPDATE rental_orders SET cancelled_at = ?, cancel_fee = ? WHERE id = ?", at(at), fee, order);
    }

    // ---------- Đọc kết quả ----------

    private static List<Long> numbers(JsonNode node, String... fields) {
        return List.of(fields).stream().map(f -> node.path(f).asLong()).toList();
    }

    private static long sum(JsonNode rows, String field) {
        return StreamSupport.stream(rows.spliterator(), false).mapToLong(r -> r.path(field).asLong()).sum();
    }

    private Map<String, List<Row>> excel(Account admin) throws Exception {
        byte[] file = get("/api/admin/reports/export", admin, "from", FROM, "to", TO).expect(200).bytes();
        Map<String, List<Row>> sheets = new LinkedHashMap<>();
        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(file))) {
            for (Sheet s : workbook.getSheets().toList()) {
                sheets.put(s.getName(), s.read());
            }
        }
        return sheets;
    }

    private static long money(Row row, int col) {
        return ((BigDecimal) row.getCell(col).getValue()).longValueExact();
    }
}
