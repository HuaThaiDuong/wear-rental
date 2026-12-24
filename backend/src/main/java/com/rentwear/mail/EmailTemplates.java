package com.rentwear.mail;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.rentwear.config.TimeConfig;
import com.rentwear.fitting.FittingAppointment;
import com.rentwear.notification.NotificationKind;
import com.rentwear.notification.NotificationTexts;
import com.rentwear.notification.NotificationTexts.Text;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.store.Store;

/**
 * Nội dung email: tiêu đề, câu mở đầu lấy từ NotificationTexts, thêm bảng chi tiết và nút về web. Gọi khi transaction còn
 * mở (đọc dòng đơn, cửa hàng). Mọi chữ đều escape HTML ở page(): các hàm khác truyền chữ thường.
 */
@Component
public class EmailTemplates {
    private static final DateTimeFormatter VN_TIME = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy")
            .withZone(TimeConfig.VIETNAM);

    private final String frontendUrl;

    public EmailTemplates(@Value("${app.frontend-url}") String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public record Email(String subject, String html) {
    }

    private record Button(String label, String url) {
    }

    public Email order(NotificationKind kind, RentalOrder o) {
        Map<String, String> rows = orderRows(o, kind == NotificationKind.RETURN_REMINDER
                || kind == NotificationKind.ORDER_OVERDUE);
        switch (kind) {
            case ORDER_CONFIRMED -> {
                rows.put("Tiền thuê", vnd(o.getRentalFee()));
                if (o.getDiscountAmount() > 0) {
                    rows.put("Giảm giá (" + o.getVoucherCode() + ")", "−" + vnd(o.getDiscountAmount()));
                }
                rows.put("Tiền cọc", vnd(o.getDepositAmount()));
                rows.put("Tổng cộng", vnd(o.getTotalAmount()));
            }
            case ORDER_CANCELLED -> {
                rows.put("Phí hủy", vnd(orZero(o.getCancelFee())));
                rows.put("Tiền hoàn lại", vnd(orZero(o.getRefundAmount())));
            }
            case ORDER_RETURNED -> {
                rows.put("Phí trễ", vnd(orZero(o.getLateFee())));
                rows.put("Phí hư hỏng", vnd(orZero(o.getDamageFee())));
                rows.put("Tiền cọc", vnd(o.getDepositAmount()));
                rows.put("Cọc hoàn lại", vnd(orZero(o.getDepositRefund())));
                if (orZero(o.getExtraCharge()) > 0) {
                    rows.put("Thu thêm", vnd(o.getExtraCharge()));
                }
            }
            default -> {
            }
        }
        return aboutOrder(NotificationTexts.customer(kind, o), o, rows);
    }

    public Email extension(NotificationKind kind, OrderExtension e) {
        Map<String, String> rows = orderRows(e.getOrder(), true);
        rows.put(kind == NotificationKind.ORDER_EXTENDED ? "Phí gia hạn" : "Tiền hoàn lại", vnd(e.getFee()));
        return aboutOrder(NotificationTexts.customer(kind, e), e.getOrder(), rows);
    }

    public Email fitting(NotificationKind kind, FittingAppointment f) {
        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Ngày", NotificationTexts.date(f.getFitDate()));
        rows.put("Giờ", NotificationTexts.hours(f));
        rows.put("Sản phẩm", f.getItems().stream()
                .map(i -> i.getProduct().getName() + (i.getSize() == null ? "" : " (" + i.getSize() + ")"))
                .collect(Collectors.joining("\n")));
        Text text = NotificationTexts.customer(kind, f);
        return new Email(text.title() + " – " + NotificationTexts.date(f.getFitDate()), page(text.title(),
                f.getCustomerName(), List.of(text.body()), rows, new Button("Xem lịch thử đồ", frontendUrl + text.link()),
                f.getStore()));
    }

    public Email passwordReset(String name, String link, Instant expiresAt, Store store) {
        return new Email("Đặt lại mật khẩu RentWear", page("Đặt lại mật khẩu", name,
                List.of("Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn. Bấm nút bên dưới để đặt mật "
                        + "khẩu mới.",
                        "Link dùng được một lần, hết hạn lúc " + time(expiresAt)
                                + ". Nếu bạn không yêu cầu, hãy bỏ qua email này, mật khẩu của bạn không thay đổi."),
                Map.of(), new Button("Đặt lại mật khẩu", link), store));
    }

    public Email passwordChanged(String name, Instant changedAt, Store store) {
        return new Email("Mật khẩu RentWear đã thay đổi", page("Mật khẩu đã thay đổi", name,
                List.of("Mật khẩu tài khoản của bạn vừa được đổi lúc " + time(changedAt) + ".",
                        "Nếu không phải bạn, liên hệ cửa hàng ngay."),
                Map.of(), new Button("Mở RentWear", frontendUrl), store));
    }

    /** "15:30 ngày 24/12/2026", giờ VN. */
    String time(Instant at) {
        return VN_TIME.format(at);
    }

    private Email aboutOrder(Text text, RentalOrder o, Map<String, String> rows) {
        // Đơn tại quầy không gắn tài khoản: khách không mở được trang đơn
        Button button = o.getUserId() == null ? new Button("Mở RentWear", frontendUrl)
                : new Button("Xem đơn thuê", frontendUrl + text.link());
        return new Email(text.title() + " – " + OrderCodes.format(o.getId()),
                page(text.title(), o.getCustomerName(), List.of(text.body()), rows, button, o.getStore()));
    }

    /** Mã đơn, ngày, các bộ (gộp bộ giống nhau). heldOnly: chỉ các bộ khách chưa trả. */
    private static Map<String, String> orderRows(RentalOrder o, boolean heldOnly) {
        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Mã đơn", OrderCodes.format(o.getId()));
        rows.put("Ngày nhận", NotificationTexts.date(o.getStartDate()));
        rows.put("Ngày trả", NotificationTexts.date(o.getEndDate()));
        rows.put("Sản phẩm", o.getItems().stream()
                .filter(i -> !heldOnly || i.getReturnedAt() == null)
                .collect(Collectors.groupingBy(EmailTemplates::itemLabel, LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream().map(e -> e.getKey() + " × " + e.getValue()).collect(Collectors.joining("\n")));
        return rows;
    }

    private static String itemLabel(RentalOrderItem i) {
        return i.getProductName() + " (" + i.getSize() + (i.getColor() == null ? "" : ", " + i.getColor()) + ")";
    }

    /** Khung chung: một cột 600px, CSS viết thẳng trong thẻ, không ảnh ngoài. Escape mọi chữ ở đây. */
    private static String page(String heading, String name, List<String> paragraphs, Map<String, String> rows,
            Button button, Store store) {
        StringBuilder html = new StringBuilder("""
                <!DOCTYPE html><html lang="vi"><head><meta charset="utf-8">\
                <meta name="viewport" content="width=device-width"></head>
                <body style="margin:0;padding:24px 12px;background:#f5f3ef;font-family:Arial,Helvetica,sans-serif;\
                color:#2b2622;font-size:15px;line-height:1.6">
                <div style="max-width:600px;margin:0 auto;background:#ffffff;border-radius:8px;padding:28px">
                <p style="margin:0 0 20px;font-size:18px;font-weight:bold">RentWear</p>
                """);
        html.append("<h1 style=\"margin:0 0 16px;font-size:22px;line-height:1.3\">").append(esc(heading)).append("</h1>\n");
        paragraph(html, "Xin chào " + name + ",");
        paragraphs.forEach(p -> paragraph(html, p));
        if (!rows.isEmpty()) {
            html.append("<table role=\"presentation\" style=\"width:100%;border-collapse:collapse;margin:0 0 20px\">\n");
            rows.forEach((label, value) -> html
                    .append("<tr><td style=\"padding:8px 12px 8px 0;border-bottom:1px solid #e8e3da;color:#6b625a;")
                    .append("vertical-align:top\">").append(esc(label))
                    .append("</td><td style=\"padding:8px 0;border-bottom:1px solid #e8e3da;text-align:right\">")
                    .append(esc(value)).append("</td></tr>\n"));
            html.append("</table>\n");
        }
        html.append("<p style=\"margin:0 0 24px\"><a href=\"").append(esc(button.url()))
                .append("\" style=\"display:inline-block;padding:12px 22px;background:#2b2622;color:#ffffff;")
                .append("text-decoration:none;border-radius:6px\">").append(esc(button.label())).append("</a></p>\n");
        if (store != null) {
            html.append("<p style=\"margin:0;padding-top:16px;border-top:1px solid #e8e3da;color:#6b625a;font-size:13px\">")
                    .append(esc(store.getName() + "\n" + store.getAddress() + ", " + store.getCity()
                            + (store.getPhone() == null ? "" : "\nĐiện thoại: " + store.getPhone())))
                    .append("</p>\n");
        }
        return html.append("</div></body></html>").toString();
    }

    private static void paragraph(StringBuilder html, String text) {
        html.append("<p style=\"margin:0 0 16px\">").append(esc(text)).append("</p>\n");
    }

    /** UTF-8: chỉ đổi ký tự HTML, giữ nguyên chữ có dấu. */
    private static String esc(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8").replace("\n", "<br>");
    }

    private static long orZero(Long amount) {
        return amount == null ? 0 : amount;
    }

    private static String vnd(long amount) {
        return OrderEventService.vnd(amount);
    }
}
