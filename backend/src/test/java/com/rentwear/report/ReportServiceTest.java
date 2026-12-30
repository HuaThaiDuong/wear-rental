package com.rentwear.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.ReadingOptions;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.config.TimeConfig;
import com.rentwear.dashboard.DashboardQueries;
import com.rentwear.dashboard.DashboardQueries.RevenueDay;
import com.rentwear.dashboard.dto.CashFlowDay;
import com.rentwear.dashboard.dto.RevenueDto;
import com.rentwear.job.JobRunner;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.report.ReportService.OrderRow;
import com.rentwear.report.ReportService.PaymentRow;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;

// Gọi qua HTTP rồi đọc lại file. SQL so với Admin Dashboard trên Postgres ở ReportQueriesIntegrationTest
@WebMvcTest(value = ReportController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, ReportService.class, ReportServiceTest.FixedClock.class})
class ReportServiceTest {
    private static final LocalDate FROM = LocalDate.parse("2026-12-20");
    private static final LocalDate TO = LocalDate.parse("2026-12-21");
    private static final String URL = "/api/admin/reports/export?from=2026-12-20&to=2026-12-21";
    // Tên khách và mã giao dịch cố ý viết như công thức; ký tự điều khiển không được làm hỏng file
    private static final String EVIL_NAME = "=HYPERLINK(\"http://x\",\"A&B\")";
    private static final String EVIL_REFERENCE = "+cmd|' /C calc'!A0";

    @TestConfiguration
    static class FixedClock {
        // 0h30 ngày 22/12 giờ VN
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-21T17:30:00Z"), TimeConfig.VIETNAM);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;
    @MockitoBean
    private DashboardQueries queries;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private AuditService audit;
    @MockitoBean
    private JobRunner jobRunner;
    @MockitoBean
    private OrderExpiryService expiry;
    @MockitoBean
    private EntityManager em;
    @MockitoBean
    private PlatformTransactionManager transactionManager;

    private final List<OrderRow> orders = new ArrayList<>();
    private final List<PaymentRow> payments = new ArrayList<>();

    @BeforeEach
    void setUp() {
        given(queries.revenue(FROM, TO)).willReturn(new RevenueDto(900_000, 50_000, 20_000, 30_000, 1_000_000));
        given(queries.revenueByDay(FROM, TO)).willReturn(List.of(
                new RevenueDay(FROM, new RevenueDto(600_000, 0, 20_000, 30_000, 650_000)),
                new RevenueDay(TO, new RevenueDto(300_000, 50_000, 0, 0, 350_000))));
        given(queries.cashFlow(FROM, TO)).willReturn(
                List.of(new CashFlowDay(FROM, 2_000_000, 0), new CashFlowDay(TO, 0, 700_000)));
        User admin = new User();
        admin.setFullName("Quản trị");
        given(userRepository.findById(7L)).willReturn(Optional.of(admin));
        orders.add(order(12L, EVIL_NAME));
        payments.add(new PaymentRow(Instant.parse("2026-12-19T17:05:00Z"), 12L, EVIL_NAME, PaymentType.CHARGE,
                PaymentPurpose.RENTAL, PaymentMethod.VNPAY, 2_000_000L, EVIL_REFERENCE, null));
        payments.add(new PaymentRow(Instant.parse("2026-12-21T03:00:00Z"), 12L, "Trần\u0001 Thị Ánh",
                PaymentType.REFUND, PaymentPurpose.DEPOSIT_REFUND, PaymentMethod.CASH, 700_000L, null, "Nhân viên"));
        given(em.createNativeQuery(any(String.class))).willReturn(mock(Query.class));
        queryReturns(OrderRow.class, orders);
        queryReturns(PaymentRow.class, payments);
    }

    private <T> void queryReturns(Class<T> type, List<T> rows) {
        TypedQuery<T> query = mock(TypedQuery.class, RETURNS_SELF);
        given(query.getResultList()).willReturn(rows);
        given(em.createQuery(any(String.class), eq(type))).willReturn(query);
    }

    private static OrderRow order(long id, String customer) {
        return new OrderRow(id, Instant.parse("2026-12-19T17:01:00Z"), OrderChannel.ONLINE,
                RentalOrderStatus.PICKED_UP, customer, "0912345678", FROM, TO, 2, 3L, 1_000_000L, "CHAOBAN",
                100_000L, 1_100_000L, 2_000_000L, 50_000L, 20_000L, 0L);
    }

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private byte[] export() throws Exception {
        return mockMvc.perform(get(URL).with(as("ADMIN"))).andExpect(status().isOk())
                .andExpect(content().contentType(ReportController.XLSX))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"bao-cao-2026-12-20-den-2026-12-21.xlsx\""))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private static Map<String, List<Row>> open(byte[] file) throws Exception {
        Map<String, List<Row>> sheets = new LinkedHashMap<>();
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(file),
                new ReadingOptions(true, false))) {
            for (Sheet s : wb.getSheets().toList()) {
                sheets.put(s.getName(), s.read());
            }
        }
        return sheets;
    }

    private static long money(Row row, int col) {
        Cell cell = row.getCell(col);
        assertThat(cell.getType()).isEqualTo(CellType.NUMBER);
        assertThat(cell.getDataFormatString()).isEqualTo("#,##0");
        return ((BigDecimal) cell.getValue()).longValueExact();
    }

    private static List<String> columns(List<Row> sheet) {
        return sheet.getFirst().stream().map(Cell::asString).toList();
    }

    @Test
    void fourSheets_columnsFollowContract() throws Exception {
        Map<String, List<Row>> wb = open(export());
        assertThat(wb).containsOnlyKeys("Tổng quan", "Doanh thu theo ngày", "Đơn thuê", "Thu chi");
        assertThat(columns(wb.get("Tổng quan"))).containsExactly("Khoảng ngày", "Tiền thuê", "Phí trễ", "Phí hư hỏng",
                "Phí hủy", "Tổng doanh thu", "Tổng thu", "Tổng chi", "Chênh lệch", "Ngày xuất", "Người xuất");
        assertThat(columns(wb.get("Doanh thu theo ngày"))).containsExactly("Ngày", "Tiền thuê", "Phí trễ",
                "Phí hư hỏng", "Phí hủy", "Tổng");
        assertThat(columns(wb.get("Đơn thuê"))).containsExactly("Mã đơn", "Ngày tạo", "Kênh", "Trạng thái", "Khách",
                "SĐT", "Ngày nhận", "Ngày trả", "Số ngày", "Số bộ", "Tiền thuê", "Mã giảm giá", "Giảm giá", "Cọc",
                "Tổng", "Phí trễ", "Phí hư hỏng", "Phí hủy");
        assertThat(columns(wb.get("Thu chi"))).containsExactly("Thời điểm", "Mã đơn", "Khách", "Thu/chi", "Mục đích",
                "Hình thức", "Số tiền", "Mã giao dịch", "Người xử lý");
    }

    @Test
    void totalsMatchDashboard_moneyOutIsNegative_timesInVietnam() throws Exception {
        Map<String, List<Row>> wb = open(export());

        Row overview = wb.get("Tổng quan").get(1);
        assertThat(overview.getCellText(0)).isEqualTo("20/12/2026 – 21/12/2026");
        assertThat(money(overview, 5)).isEqualTo(1_000_000);
        assertThat(money(overview, 6)).isEqualTo(2_000_000);
        assertThat(money(overview, 7)).isEqualTo(-700_000);
        assertThat(money(overview, 8)).isEqualTo(1_300_000);
        assertThat(overview.getCell(9).asDate()).isEqualTo(LocalDateTime.parse("2026-12-22T00:30:00"));
        assertThat(overview.getCellText(10)).isEqualTo("Quản trị");

        List<Row> days = wb.get("Doanh thu theo ngày");
        assertThat(days).hasSize(4);
        assertThat(days.get(1).getCell(0).asDate().toLocalDate()).isEqualTo(FROM);
        assertThat(days.get(3).getCellText(0)).isEqualTo("Tổng");
        assertThat(List.of(money(days.get(3), 1), money(days.get(3), 2), money(days.get(3), 3), money(days.get(3), 4),
                money(days.get(3), 5))).containsExactly(900_000L, 50_000L, 20_000L, 30_000L, 1_000_000L);

        List<Row> cash = wb.get("Thu chi");
        assertThat(money(cash.get(1), 6)).isEqualTo(2_000_000);
        assertThat(money(cash.get(2), 6)).isEqualTo(-700_000);
        assertThat(cash.get(2).getCellText(3)).isEqualTo("Chi");
        assertThat(cash.get(1).getCell(0).asDate()).isEqualTo(LocalDateTime.parse("2026-12-20T00:05:00"));
    }

    @Test
    void customerInput_isTextNeverFormula(@TempDir Path dir) throws Exception {
        byte[] file = export();
        Map<String, List<Row>> wb = open(file);

        for (Cell c : List.of(wb.get("Đơn thuê").get(1).getCell(4), wb.get("Thu chi").get(1).getCell(2))) {
            assertThat(c.getType()).isEqualTo(CellType.STRING);
            assertThat(c.getFormula()).isNull();
            assertThat(c.asString()).isEqualTo(EVIL_NAME);
        }
        assertThat(wb.get("Thu chi").get(1).getCell(7).asString()).isEqualTo(EVIL_REFERENCE);
        assertThat(wb.get("Thu chi").get(2).getCell(2).asString()).isEqualTo("Trần Thị Ánh");
        assertThat(wb.get("Đơn thuê").get(1).getCell(5).asString()).isEqualTo("0912345678");
        Path saved = Files.write(dir.resolve("r.xlsx"), file);
        try (ZipFile zip = new ZipFile(saved.toFile())) {
            for (ZipEntry e : Collections.list(zip.entries())) {
                assertThat(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8))
                        .doesNotContain("<f>");
            }
        }
    }

    @Test
    void manyRows_allWritten() throws Exception {
        for (long id = 13; id < 1512; id++) {
            orders.add(order(id, "Khách " + id));
        }
        List<Row> sheet = open(export()).get("Đơn thuê");
        assertThat(sheet).hasSize(1501);
        assertThat(sheet.get(1500).getCellText(0)).isEqualTo("RW001511");
    }

    @Test
    void readsInOneSnapshot_closesTransaction_thenLogs() throws Exception {
        export();
        var steps = inOrder(jobRunner, expiry, transactionManager, em, queries, audit);
        steps.verify(jobRunner).runIfStale();
        steps.verify(expiry).expireOverdue();
        steps.verify(transactionManager).getTransaction(argThat(d -> d.isReadOnly()));
        steps.verify(em).createNativeQuery(contains("REPEATABLE READ"));
        steps.verify(queries).cashFlow(FROM, TO);
        steps.verify(transactionManager).commit(any());
        steps.verify(audit).log(AuditAction.REPORT_EXPORTED, AuditTarget.REPORT, null, "Báo cáo Excel",
                "20/12/2026 – 21/12/2026");
    }

    @Test
    void badRange_is400Json_nothingRead() throws Exception {
        for (String q : List.of("", "?from=2026-12-01", "?to=2026-12-01", "?from=2026-12-02&to=2026-12-01",
                "?from=2025-12-01&to=2026-12-02")) { // 367 ngày
            mockMvc.perform(get("/api/admin/reports/export" + q).with(as("ADMIN"))).andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                    .andExpect(jsonPath("$.message").value("Khoảng ngày không hợp lệ"));
        }
        mockMvc.perform(get("/api/admin/reports/export?from=x&to=y").with(as("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        verifyNoInteractions(jobRunner, expiry, em, audit);
    }

    @Test
    void adminOnly() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(URL).with(as("STAFF"))).andExpect(status().isForbidden());
    }
}
