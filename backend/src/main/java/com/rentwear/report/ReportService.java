package com.rentwear.report;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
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
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * Số liệu báo cáo Excel (contract Iter4 3.7, 5.3). Đọc hết ra record trong một transaction chỉ đọc; ReportWorkbook ghi
 * file sau khi transaction đã đóng, để khách tải chậm không giữ kết nối DB.
 */
@Service
public class ReportService {
    static final int MAX_DAYS = 366;
    static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DashboardQueries queries;
    private final UserRepository userRepository;
    private final AuditService audit;
    private final JobRunner jobRunner;
    private final OrderExpiryService expiry;
    private final EntityManager em;
    private final Clock clock;
    private final TransactionTemplate readTx;

    public ReportService(DashboardQueries queries, UserRepository userRepository, AuditService audit,
            JobRunner jobRunner, OrderExpiryService expiry, EntityManager em, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.queries = queries;
        this.userRepository = userRepository;
        this.audit = audit;
        this.jobRunner = jobRunner;
        this.expiry = expiry;
        this.em = em;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    record Report(LocalDate from, LocalDate to, RevenueDto revenue, long moneyIn, long moneyOut, List<RevenueDay> days,
            List<OrderRow> orders, List<PaymentRow> payments, Instant exportedAt, String exportedBy) {

        String range() {
            return from.format(VN_DATE) + " – " + to.format(VN_DATE);
        }
    }

    record OrderRow(Long id, Instant createdAt, OrderChannel channel, RentalOrderStatus status, String customerName,
            String customerPhone, LocalDate startDate, LocalDate endDate, Integer rentalDays, Long items,
            Long rentalFee, String voucherCode, Long discountAmount, Long depositAmount, Long totalAmount,
            Long lateFee, Long damageFee, Long cancelFee) {
    }

    record PaymentRow(Instant paidAt, Long orderId, String customerName, PaymentType type, PaymentPurpose purpose,
            PaymentMethod method, Long amount, String reference, String processedBy) {
    }

    /** Khoảng ngày sai thì ném lỗi 400 trước khi đọc gì. */
    Report load(LocalDate from, LocalDate to, Long adminId) {
        if (from == null || to == null || from.isAfter(to) || ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw ApiException.badRequest("Khoảng ngày không hợp lệ");
        }
        // Như Admin Dashboard: job hủy đơn, hết hạn đơn chạy trước thì hai bên mới ra cùng số
        jobRunner.runIfStale();
        expiry.expireOverdue();
        Report report = readTx.execute(s -> read(from, to, adminId));
        audit.log(AuditAction.REPORT_EXPORTED, AuditTarget.REPORT, null, "Báo cáo Excel", report.range());
        return report;
    }

    private Report read(LocalDate from, LocalDate to, Long adminId) {
        // Mọi câu đọc cùng một ảnh chụp dữ liệu, bốn sheet không lệch nhau khi có đơn vừa đổi. Phải là câu đầu tiên của
        // transaction. Không dùng setIsolationLevel: driver đặt ở mức phiên, không chỉ transaction này
        em.createNativeQuery("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ").executeUpdate();
        Instant start = from.atStartOfDay(TimeConfig.VIETNAM).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(TimeConfig.VIETNAM).toInstant();
        List<CashFlowDay> cash = queries.cashFlow(from, to);
        return new Report(from, to, queries.revenue(from, to), cash.stream().mapToLong(CashFlowDay::in).sum(),
                cash.stream().mapToLong(CashFlowDay::out).sum(), queries.revenueByDay(from, to),
                orders(start, end), payments(start, end), Instant.now(clock),
                userRepository.findById(adminId).map(User::getFullName).orElse(null));
    }

    /** Đơn tạo trong khoảng. Phí cộng từ từng bộ đã trả, nên đơn mới trả một phần cũng có. */
    private List<OrderRow> orders(Instant start, Instant end) {
        return em.createQuery("""
                select o.id, o.createdAt, o.channel, o.status, o.customerName, o.customerPhone, o.startDate, o.endDate,
                       o.rentalDays, count(i), o.rentalFee, o.voucherCode, o.discountAmount, o.depositAmount,
                       o.totalAmount, coalesce(sum(i.lateFee), 0L), coalesce(sum(i.damageFee), 0L),
                       coalesce(o.cancelFee, 0L)
                from RentalOrder o left join o.items i
                where o.createdAt >= :start and o.createdAt < :end
                group by o.id order by o.createdAt, o.id""", OrderRow.class)
                .setParameter("start", start).setParameter("end", end).getResultList();
    }

    /** Khoản đã thu, đã chi: cùng điều kiện với DashboardQueries.cashFlow. */
    private List<PaymentRow> payments(Instant start, Instant end) {
        return em.createQuery("""
                select p.paidAt, o.id, o.customerName, p.type, p.purpose, p.method, p.amount, p.reference,
                       coalesce(done.fullName, made.fullName)
                from Payment p join p.order o left join p.processedBy done left join p.createdBy made
                where p.status = com.rentwear.payment.PaymentStatus.PAID and p.paidAt >= :start and p.paidAt < :end
                order by p.paidAt, p.id""", PaymentRow.class)
                .setParameter("start", start).setParameter("end", end).getResultList();
    }
}
