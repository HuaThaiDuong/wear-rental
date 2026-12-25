package com.rentwear.report;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import com.rentwear.config.TimeConfig;
import com.rentwear.dashboard.DashboardQueries.RevenueDay;
import com.rentwear.dashboard.dto.RevenueDto;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.report.ReportService.OrderRow;
import com.rentwear.report.ReportService.PaymentRow;
import com.rentwear.report.ReportService.Report;

/** Ghi báo cáo ra .xlsx, 4 sheet (contract Iter4 5.3). Nhãn giống utils/orders.js ở frontend. */
final class ReportWorkbook {
    // Đẩy các dòng đã ghi ra luồng, không giữ cả sheet trong bộ nhớ (Render 512MB)
    private static final int FLUSH_ROWS = 500;

    private ReportWorkbook() {
    }

    /** Không dùng try-with-resources: lỗi giữa chừng mà vẫn đóng file thì ra file mở được nhưng thiếu dòng. */
    static void write(Report r, OutputStream out) throws IOException {
        Workbook wb = new Workbook(out, "RentWear", "1.0");
        overview(wb, r);
        revenue(wb, r);
        orders(wb, r);
        payments(wb, r);
        wb.finish();
    }

    private static void overview(Workbook wb, Report r) throws IOException {
        Worksheet ws = sheet(wb, "Tổng quan", new String[] {"Khoảng ngày", "Tiền thuê", "Phí trễ", "Phí hư hỏng",
                "Phí hủy", "Tổng doanh thu", "Tổng thu", "Tổng chi", "Chênh lệch", "Ngày xuất", "Người xuất"},
                26, 15, 15, 15, 15, 16, 16, 16, 16, 18, 26);
        RevenueDto v = r.revenue();
        row(ws, 1, r.range(), v.rental(), v.lateFees(), v.damageFees(), v.cancelFees(), v.total(), r.moneyIn(),
                -r.moneyOut(), r.moneyIn() - r.moneyOut(), r.exportedAt(), r.exportedBy());
        ws.finish();
    }

    private static void revenue(Workbook wb, Report r) throws IOException {
        Worksheet ws = sheet(wb, "Doanh thu theo ngày", new String[] {"Ngày", "Tiền thuê", "Phí trễ", "Phí hư hỏng",
                "Phí hủy", "Tổng"}, 13, 15, 15, 15, 15, 16);
        int n = 1;
        long rental = 0;
        long late = 0;
        long damage = 0;
        long cancel = 0;
        long total = 0;
        for (RevenueDay d : r.days()) {
            RevenueDto v = d.revenue();
            row(ws, n++, d.day(), v.rental(), v.lateFees(), v.damageFees(), v.cancelFees(), v.total());
            rental += v.rental();
            late += v.lateFees();
            damage += v.damageFees();
            cancel += v.cancelFees();
            total += v.total();
        }
        row(ws, n, "Tổng", rental, late, damage, cancel, total);
        ws.range(n, 0, n, 5).style().bold().set();
        ws.finish();
    }

    private static void orders(Workbook wb, Report r) throws IOException {
        Worksheet ws = sheet(wb, "Đơn thuê", new String[] {"Mã đơn", "Ngày tạo", "Kênh", "Trạng thái", "Khách", "SĐT",
                "Ngày nhận", "Ngày trả", "Số ngày", "Số bộ", "Tiền thuê", "Mã giảm giá", "Giảm giá", "Cọc", "Tổng",
                "Phí trễ", "Phí hư hỏng", "Phí hủy"},
                11, 17, 12, 20, 28, 14, 12, 12, 9, 8, 14, 15, 13, 14, 14, 13, 13, 13);
        int n = 1;
        for (OrderRow o : r.orders()) {
            row(ws, n++, OrderCodes.format(o.id()), o.createdAt(), label(o.channel()), label(o.status()),
                    o.customerName(), o.customerPhone(), o.startDate(), o.endDate(), o.rentalDays(),
                    Math.toIntExact(o.items()), o.rentalFee(), o.voucherCode(), o.discountAmount(), o.depositAmount(),
                    o.totalAmount(), o.lateFee(), o.damageFee(), o.cancelFee());
        }
        ws.finish();
    }

    private static void payments(Workbook wb, Report r) throws IOException {
        Worksheet ws = sheet(wb, "Thu chi", new String[] {"Thời điểm", "Mã đơn", "Khách", "Thu/chi", "Mục đích",
                "Hình thức", "Số tiền", "Mã giao dịch", "Người xử lý"}, 17, 11, 28, 9, 20, 15, 15, 24, 26);
        int n = 1;
        for (PaymentRow p : r.payments()) {
            boolean refund = p.type() == PaymentType.REFUND;
            row(ws, n++, p.paidAt(), OrderCodes.format(p.orderId()), p.customerName(), refund ? "Chi" : "Thu",
                    label(p.purpose()), label(p.method()), refund ? -p.amount() : p.amount(), p.reference(),
                    p.processedBy());
        }
        ws.finish();
    }

    /** Sheet mới với dòng tiêu đề đứng yên khi cuộn. */
    private static Worksheet sheet(Workbook wb, String name, String[] headers, int... widths) {
        Worksheet ws = wb.newWorksheet(name);
        for (int c = 0; c < headers.length; c++) {
            ws.width(c, widths[c]);
            ws.value(0, c, headers[c]);
        }
        ws.range(0, 0, 0, headers.length - 1).style().bold().fillColor("E7E6E6").set();
        ws.freezePane(0, 1);
        return ws;
    }

    /** Kiểu của giá trị quyết định định dạng ô. Long là tiền, Integer là số đếm. Chuỗi luôn là ô chữ, không thành công thức. */
    private static void row(Worksheet ws, int r, Object... cells) throws IOException {
        for (int c = 0; c < cells.length; c++) {
            switch (cells[c]) {
                case null -> { }
                case String s -> ws.value(r, c, s);
                case Integer count -> ws.value(r, c, count);
                case Long money -> {
                    ws.value(r, c, money);
                    ws.style(r, c).format("#,##0").set();
                }
                case LocalDate day -> {
                    ws.value(r, c, day);
                    ws.style(r, c).format("dd/mm/yyyy").set();
                }
                case Instant time -> {
                    ws.value(r, c, LocalDateTime.ofInstant(time, TimeConfig.VIETNAM).truncatedTo(ChronoUnit.SECONDS));
                    ws.style(r, c).format("dd/mm/yyyy hh:mm").set();
                }
                default -> throw new IllegalArgumentException("Kiểu ô chưa hỗ trợ: " + cells[c].getClass());
            }
        }
        if (r % FLUSH_ROWS == 0) {
            ws.flush();
        }
    }

    private static String label(OrderChannel channel) {
        return switch (channel) {
            case ONLINE -> "Đặt online";
            case WALK_IN -> "Tại quầy";
        };
    }

    private static String label(RentalOrderStatus status) {
        return switch (status) {
            case PENDING_PAYMENT -> "Chờ thanh toán";
            case CONFIRMED -> "Đã xác nhận";
            case PICKED_UP -> "Đang thuê";
            case RETURNED -> "Đã trả đồ";
            case COMPLETED -> "Hoàn tất";
            case CANCELLED -> "Đã hủy";
            case EXPIRED -> "Hết hạn thanh toán";
        };
    }

    private static String label(PaymentPurpose purpose) {
        return switch (purpose) {
            case RENTAL -> "Tiền thuê + cọc";
            case EXTENSION -> "Tiền gia hạn";
            case EXTRA_FEE -> "Phí vượt cọc";
            case DEPOSIT_REFUND -> "Hoàn cọc";
            case CANCEL_REFUND -> "Hoàn tiền hủy";
            case OVERPAY_REFUND -> "Hoàn tiền trả thừa";
        };
    }

    private static String label(PaymentMethod method) {
        return switch (method) {
            case PAYOS -> "QR PayOS";
            case VNPAY -> "VNPay";
            case CASH -> "Tiền mặt";
            case BANK_TRANSFER -> "Chuyển khoản";
        };
    }
}
