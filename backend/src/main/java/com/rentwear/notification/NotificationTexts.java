package com.rentwear.notification;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import com.rentwear.fitting.FittingAppointment;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.extension.OrderExtension;

/**
 * Câu chữ của mọi sự kiện (contract Iter4 3.4), dùng cho chuông và làm phần mở đầu của email. Chữ thường, chưa escape
 * HTML. Ghi ngày cụ thể, không ghi "hôm nay", "ngày mai": email có thể tới tay khách vào ngày hôm sau.
 * Độ dài luôn vừa cột (tiêu đề 150, nội dung 500): tên ≤ 100, lý do ≤ 255 ký tự.
 */
public final class NotificationTexts {
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private NotificationTexts() {
    }

    /** link: đường dẫn trong web, bắt đầu bằng "/". */
    public record Text(String title, String body, String link) {
    }

    // ---------- Đơn thuê ----------

    public static Text customer(NotificationKind kind, RentalOrder o) {
        String link = "/account/rentals/" + o.getId();
        String order = "Đơn " + OrderCodes.format(o.getId());
        return switch (kind) {
            case ORDER_CONFIRMED -> new Text("Đặt thuê thành công", order + (o.getStatus() == RentalOrderStatus.CONFIRMED
                    ? ", nhận đồ ngày " + date(o.getStartDate()) + "."
                            + (o.isAwaitingPickupPayment() ? " Thanh toán " + vnd(o.getTotalAmount()) + " khi nhận đồ." : "")
                    // Đơn tại quầy giao ngay
                    : " đã giao đồ, trả đồ ngày " + date(o.getEndDate()) + "."), link);
            case ORDER_CANCELLED -> new Text("Đơn thuê đã hủy", order
                    + (o.getCancelledBy() == CancelledBy.CUSTOMER ? " đã hủy theo yêu cầu của bạn."
                            : " đã bị hủy." + reason(o.getCancelReason()))
                    + (positive(o.getCancelFee()) ? " Phí hủy " + vnd(o.getCancelFee()) + "." : "")
                    + (positive(o.getRefundAmount()) ? " Cửa hàng sẽ hoàn lại " + vnd(o.getRefundAmount()) + "." : ""),
                    link);
            case RETURN_REMINDER -> new Text("Sắp tới ngày trả đồ", order + " cần trả đồ ngày " + date(o.getEndDate())
                    + ". Trả đúng hẹn để không bị tính phí trễ.", link);
            case ORDER_OVERDUE -> new Text("Đơn thuê đã quá hạn trả", order + " phải trả đồ ngày " + date(o.getEndDate())
                    + ". Vui lòng trả đồ sớm, phí trễ tính theo từng ngày.", link);
            case ORDER_RETURNED -> new Text("Đã trả đủ đồ", order + " đã trả đủ đồ. Phí trễ " + vnd(orZero(o.getLateFee()))
                    + ", phí hư hỏng " + vnd(orZero(o.getDamageFee())) + ". " + settlement(o), link);
            default -> throw notFor(kind, "khách, đơn thuê");
        };
    }

    public static Text staff(NotificationKind kind, RentalOrder o) {
        String order = "Đơn " + OrderCodes.format(o.getId()) + " của " + o.getCustomerName();
        String link = "/staff/orders/" + o.getId();
        return switch (kind) {
            case ORDER_CONFIRMED -> new Text("Có đơn mới", order + ", nhận đồ ngày " + date(o.getStartDate()) + ", tổng "
                    + vnd(o.getTotalAmount())
                    + (o.isAwaitingPickupPayment() ? " (thanh toán khi nhận đồ)." : " (đã thanh toán)."), link);
            case ORDER_CANCELLED -> new Text("Khách hủy đơn", order + ", nhận đồ ngày " + date(o.getStartDate())
                    + ", đã bị khách hủy." + reason(o.getCancelReason())
                    + (positive(o.getRefundAmount()) ? " Cần hoàn " + vnd(o.getRefundAmount()) + "." : ""), link);
            case ORDER_OVERDUE -> new Text("Đơn quá hạn trả", order + " (" + o.getCustomerPhone() + ") phải trả đồ ngày "
                    + date(o.getEndDate()) + ".", link);
            default -> throw notFor(kind, "nhân viên, đơn thuê");
        };
    }

    // ---------- Gia hạn ----------

    public static Text customer(NotificationKind kind, OrderExtension e) {
        RentalOrder o = e.getOrder();
        String order = "Đơn " + OrderCodes.format(o.getId());
        String link = "/account/rentals/" + o.getId();
        return switch (kind) {
            case ORDER_EXTENDED -> new Text("Gia hạn thành công", order + " đã gia hạn thêm " + extraDays(e)
                    + " ngày, phí " + vnd(e.getFee()) + ". Ngày trả đồ mới là " + date(e.getNewEndDate()) + ".", link);
            case EXTENSION_FAILED -> new Text("Gia hạn không thành công", order + " chưa gia hạn được tới "
                    + date(e.getNewEndDate()) + "." + reason(e.getFailReason()) + " Cửa hàng sẽ hoàn lại " + vnd(e.getFee())
                    + ". Ngày trả đồ vẫn là " + date(o.getEndDate()) + ".", link);
            default -> throw notFor(kind, "khách, gia hạn");
        };
    }

    public static Text staff(NotificationKind kind, OrderExtension e) {
        RentalOrder o = e.getOrder();
        String order = "Đơn " + OrderCodes.format(o.getId()) + " của " + o.getCustomerName();
        String link = "/staff/orders/" + o.getId();
        return switch (kind) {
            case ORDER_EXTENDED -> new Text("Khách gia hạn thuê", order + " gia hạn thêm " + extraDays(e)
                    + " ngày, trả đồ ngày " + date(e.getNewEndDate()) + ". Đã thanh toán " + vnd(e.getFee()) + ".", link);
            case EXTENSION_FAILED -> new Text("Gia hạn không thành công, cần hoàn tiền", order
                    + " đã trả tiền nhưng không gia hạn được tới " + date(e.getNewEndDate()) + "."
                    + reason(e.getFailReason()) + " Cần hoàn " + vnd(e.getFee()) + ".", link);
            default -> throw notFor(kind, "nhân viên, gia hạn");
        };
    }

    // ---------- Lịch thử đồ ----------

    public static Text customer(NotificationKind kind, FittingAppointment f) {
        String link = "/account/fittings";
        return switch (kind) {
            case FITTING_BOOKED -> new Text("Đặt lịch thử đồ thành công", "Mời bạn tới " + f.getStore().getName() + " lúc "
                    + slot(f) + " để thử đồ.", link);
            case FITTING_CANCELLED -> new Text("Lịch thử đồ đã bị hủy", "Cửa hàng đã hủy lịch thử đồ " + slot(f) + "."
                    + reason(f.getCancelReason()) + " Bạn có thể đặt lịch khác.", link);
            default -> throw notFor(kind, "khách, lịch thử đồ");
        };
    }

    public static Text staff(NotificationKind kind, FittingAppointment f) {
        String who = f.getCustomerName() + " (" + f.getCustomerPhone() + ")";
        String link = "/staff/fittings?date=" + f.getFitDate();
        return switch (kind) {
            case FITTING_BOOKED -> new Text("Có lịch thử đồ mới", who + " hẹn thử đồ " + slot(f) + ".", link);
            case FITTING_CANCELLED_BY_CUSTOMER -> new Text("Khách hủy lịch thử đồ", who + " đã hủy lịch thử đồ " + slot(f)
                    + "." + reason(f.getCancelReason()), link);
            default -> throw notFor(kind, "nhân viên, lịch thử đồ");
        };
    }

    // ---------- Dùng chung (cả email) ----------

    public static String date(LocalDate d) {
        return d.format(VN_DATE);
    }

    /** 9 → "9:00 – 10:00" */
    public static String hours(FittingAppointment f) {
        return f.getSlotHour() + ":00 – " + (f.getSlotHour() + 1) + ":00";
    }

    private static String slot(FittingAppointment f) {
        return hours(f) + " ngày " + date(f.getFitDate());
    }

    /** Quyết toán cọc. COMPLETED: đã hoàn/thu ngay tại quầy. */
    private static String settlement(RentalOrder o) {
        boolean done = o.getStatus() == RentalOrderStatus.COMPLETED;
        if (positive(o.getExtraCharge())) {
            return done ? "Đã thu thêm " + vnd(o.getExtraCharge()) + " phần phí vượt tiền cọc."
                    : "Phí vượt tiền cọc, bạn cần thanh toán thêm " + vnd(o.getExtraCharge()) + ".";
        }
        if (positive(o.getDepositRefund())) {
            return (done ? "Đã hoàn cọc " : "Cửa hàng sẽ hoàn cọc ") + vnd(o.getDepositRefund()) + ".";
        }
        return "Phí bằng đúng tiền cọc nên không còn khoản hoàn lại.";
    }

    private static long extraDays(OrderExtension e) {
        return ChronoUnit.DAYS.between(e.getOldEndDate(), e.getNewEndDate());
    }

    private static String reason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "";
        }
        String text = reason.strip();
        return " Lý do: " + text + (text.matches("(?s).*[.!?]") ? "" : ".");
    }

    private static boolean positive(Long amount) {
        return amount != null && amount > 0;
    }

    private static long orZero(Long amount) {
        return amount == null ? 0 : amount;
    }

    private static String vnd(long amount) {
        return OrderEventService.vnd(amount);
    }

    private static IllegalArgumentException notFor(NotificationKind kind, String who) {
        return new IllegalArgumentException(kind + " không có câu cho " + who);
    }
}
