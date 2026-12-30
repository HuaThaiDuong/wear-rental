package com.rentwear.contract;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.HeaderFooter;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;

import com.rentwear.config.TimeConfig;
import com.rentwear.contract.ContractService.Contract;
import com.rentwear.contract.ContractService.Line;
import com.rentwear.contract.ContractService.Terms;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.store.StoreDto;

/** Dựng hợp đồng A4 (contract Iter4 5.4). Phông nhúng từ classpath: máy Render không có phông tiếng Việt. */
final class ContractPdf {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(TimeConfig.VIETNAM);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(TimeConfig.VIETNAM);
    private static final byte[] REGULAR = fontFile("BeVietnamPro-Regular.ttf");
    private static final byte[] BOLD = fontFile("BeVietnamPro-Bold.ttf");

    // Tạo riêng cho mỗi file: BaseFont không chắc an toàn khi nhiều request dùng chung
    private final BaseFont regular = baseFont("BeVietnamPro-Regular.ttf", REGULAR);
    private final BaseFont bold = baseFont("BeVietnamPro-Bold.ttf", BOLD);
    private final Font text = new Font(regular, 9.5f);
    private final Font strong = new Font(bold, 9.5f);
    private final Font tableText = new Font(regular, 9);
    private final Font tableHead = new Font(bold, 9);
    private final Font small = new Font(regular, 8);
    private final Font title = new Font(bold, 16);

    private ContractPdf() {
    }

    static byte[] render(Contract c) {
        return new ContractPdf().build(c);
    }

    private byte[] build(Contract c) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 36, 40);
        PdfWriter.getInstance(doc, out);
        doc.addTitle("Hợp đồng thuê trang phục " + c.code());
        HeaderFooter footer = new HeaderFooter(phrase("Hợp đồng " + c.code() + " · In lúc " + TIME.format(c.printedAt())
                + " · Trang ", small), true);
        footer.setBorder(Rectangle.NO_BORDER);
        footer.setAlignment(Element.ALIGN_CENTER);
        doc.setFooter(footer);
        doc.open();

        StoreDto store = c.store();
        doc.add(paragraph(store.name(), strong, Element.ALIGN_LEFT, 0));
        doc.add(paragraph(address(store), small, Element.ALIGN_LEFT, 0));
        doc.add(paragraph("HỢP ĐỒNG THUÊ TRANG PHỤC", title, Element.ALIGN_CENTER, 14));
        doc.add(paragraph("Mã đơn: " + c.code() + "   ·   Ngày lập: " + DATE.format(c.createdAt()), text,
                Element.ALIGN_CENTER, 2));

        doc.add(parties(c));
        doc.add(items(c));
        doc.add(money(c));
        doc.add(terms(c.terms()));
        doc.add(signatures());
        doc.close();
        return out.toByteArray();
    }

    private PdfPTable parties(Contract c) {
        PdfPTable t = table(12, 1, 1);
        PdfPCell shop = plain();
        shop.addElement(paragraph("BÊN CHO THUÊ (BÊN A)", strong, Element.ALIGN_LEFT, 0));
        shop.addElement(field("Cửa hàng", c.store().name()));
        shop.addElement(field("Địa chỉ", address(c.store())));
        shop.addElement(field("SĐT", c.store().phone()));
        t.addCell(shop);
        PdfPCell customer = plain();
        customer.addElement(paragraph("BÊN THUÊ (BÊN B)", strong, Element.ALIGN_LEFT, 0));
        customer.addElement(field("Họ tên", c.customerName()));
        customer.addElement(field("SĐT", c.customerPhone()));
        customer.addElement(field("Email", c.customerEmail()));
        t.addCell(customer);
        return t;
    }

    private PdfPTable items(Contract c) {
        PdfPTable t = table(10, 6, 29, 8, 12, 16, 14, 15);
        // Sang trang thì lặp lại dòng tiêu đề; một dòng không bị cắt đôi giữa hai trang
        t.setHeaderRows(1);
        for (String h : new String[] {"STT", "Tên", "Size", "Màu", "Mã tem", "Giá/ngày", "Cọc"}) {
            PdfPCell cell = cell(h, tableHead, Element.ALIGN_CENTER);
            cell.setGrayFill(0.92f);
            t.addCell(cell);
        }
        int n = 1;
        for (Line l : c.lines()) {
            t.addCell(cell(String.valueOf(n++), tableText, Element.ALIGN_CENTER));
            t.addCell(cell(l.productName(), tableText, Element.ALIGN_LEFT));
            t.addCell(cell(l.size(), tableText, Element.ALIGN_CENTER));
            t.addCell(cell(l.color(), tableText, Element.ALIGN_LEFT));
            t.addCell(cell(l.itemCode() + (l.returned() ? " (đã trả)" : ""), tableText, Element.ALIGN_LEFT));
            t.addCell(cell(OrderEventService.vnd(l.pricePerDay()), tableText, Element.ALIGN_RIGHT));
            t.addCell(cell(OrderEventService.vnd(l.depositAmount()), tableText, Element.ALIGN_RIGHT));
        }
        return t;
    }

    private PdfPTable money(Contract c) {
        PdfPTable t = table(10, 1, 1);
        t.setKeepTogether(true);
        PdfPCell dates = plain();
        dates.addElement(field("Ngày nhận", DATE.format(c.startDate())));
        dates.addElement(field("Ngày trả", DATE.format(c.endDate())));
        if (c.extendedFrom() != null) {
            dates.addElement(paragraph("Đã gia hạn từ " + DATE.format(c.extendedFrom()), text, Element.ALIGN_LEFT, 0));
        }
        dates.addElement(field("Số ngày thuê", c.rentalDays() + " ngày"));
        t.addCell(dates);
        PdfPCell sums = plain();
        sums.addElement(field("Tiền thuê", OrderEventService.vnd(c.rentalFee())));
        if (c.discountAmount() > 0) {
            sums.addElement(field("Giảm giá" + (c.voucherCode() == null ? "" : " (" + c.voucherCode() + ")"),
                    "-" + OrderEventService.vnd(c.discountAmount())));
        }
        sums.addElement(field("Tiền cọc", OrderEventService.vnd(c.depositAmount())));
        sums.addElement(field("Tổng cộng", OrderEventService.vnd(c.totalAmount())));
        sums.addElement(field("Thanh toán", payment(c.payAtPickup(), c.paidAt())));
        t.addCell(sums);
        return t;
    }

    private static String payment(boolean payAtPickup, Instant paidAt) {
        if (payAtPickup) {
            return "Thanh toán khi nhận đồ";
        }
        return paidAt == null ? "Chưa thanh toán" : "Đã thanh toán ngày " + DATE.format(paidAt);
    }

    private PdfPTable terms(Terms v) {
        String refund = v.depositRefundDays() == 0 ? "ngay" : "trong " + v.depositRefundDays() + " ngày";
        PdfPTable t = table(10, 1);
        t.setKeepTogether(true);
        PdfPCell cell = plain();
        cell.addElement(paragraph("ĐIỀU KHOẢN", strong, Element.ALIGN_LEFT, 0));
        for (String s : new String[] {
                "1. Bên B kiểm tra đồ khi nhận, giữ gìn đồ và trả đúng ngày ghi trong hợp đồng.",
                "2. Trả trễ: mỗi ngày trễ tính thêm " + v.lateFeePercentPerDay()
                        + "% giá thuê một ngày của từng bộ trả trễ.",
                "3. Hư hỏng, bẩn nặng: thu phí theo mức độ, không quá " + v.maxDamageFeePercent()
                        + "% tiền cọc của bộ đó.",
                "4. Mất đồ: thu " + v.lostFeePercent() + "% tiền cọc của bộ đó.",
                "5. Tiền cọc được hoàn " + refund + " sau khi cửa hàng kiểm tra đồ trả, đã trừ các khoản phí ở trên. "
                        + "Phí vượt quá tiền cọc thì Bên B trả thêm phần còn thiếu."}) {
            cell.addElement(paragraph(s, text, Element.ALIGN_LEFT, 2));
        }
        t.addCell(cell);
        return t;
    }

    private PdfPTable signatures() {
        PdfPTable t = table(16, 1, 1);
        t.setKeepTogether(true);
        for (String party : new String[] {"ĐẠI DIỆN BÊN A", "BÊN B"}) {
            PdfPCell cell = plain();
            cell.addElement(paragraph(party, strong, Element.ALIGN_CENTER, 0));
            cell.addElement(paragraph("(Ký, ghi rõ họ tên)", small, Element.ALIGN_CENTER, 0));
            cell.setMinimumHeight(100);
            t.addCell(cell);
        }
        return t;
    }

    private static String address(StoreDto s) {
        return s.address() + ", " + s.city();
    }

    private Paragraph field(String label, String value) {
        Paragraph p = paragraph(label + ": ", text, Element.ALIGN_LEFT, 0);
        p.add(new Chunk(clean(value), strong));
        return p;
    }

    private static Paragraph paragraph(String s, Font font, int align, float before) {
        Paragraph p = new Paragraph(phrase(s, font));
        p.setAlignment(align);
        p.setSpacingBefore(before);
        // Chữ hoa hai dấu (Ế, Ộ) cao hơn chữ thường, giãn dòng mặc định sẽ chạm dòng trên
        p.setLeading(font.getSize() * 1.5f);
        return p;
    }

    private static Phrase phrase(String s, Font font) {
        return new Phrase(font.getSize() * 1.5f, clean(s), font);
    }

    /** Tên gõ trên máy Mac có thể ở dạng tách dấu (e + ̂ + ́): ghép lại, không thì dấu in lệch khỏi chữ. */
    private static String clean(String s) {
        return s == null || s.isBlank() ? "–" : Normalizer.normalize(s, Normalizer.Form.NFC);
    }

    private static PdfPTable table(float before, float... widths) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        t.setSpacingBefore(before);
        return t;
    }

    private static PdfPCell plain() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingLeft(0);
        cell.setPaddingRight(12);
        return cell;
    }

    private static PdfPCell cell(String s, Font font, int align) {
        PdfPCell cell = new PdfPCell(phrase(s, font));
        cell.setHorizontalAlignment(align);
        cell.setLeading(0, 1.35f);
        cell.setPadding(4);
        cell.setPaddingBottom(6);
        return cell;
    }

    private static byte[] fontFile(String name) {
        try {
            return new ClassPathResource("fonts/" + name).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BaseFont baseFont(String name, byte[] file) {
        try {
            return BaseFont.createFont(name, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, false, file, null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
