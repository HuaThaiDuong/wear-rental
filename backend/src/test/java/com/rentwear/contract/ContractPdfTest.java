package com.rentwear.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfObject;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.rentwear.contract.ContractService.Contract;
import com.rentwear.contract.ContractService.Line;
import com.rentwear.contract.ContractService.Terms;
import com.rentwear.store.StoreDto;

class ContractPdfTest {
    private static final Line DRESS = new Line("Váy cưới đuôi cá ngọc trai", "M", "Trắng", "VC-001-M", false, 1_200_000,
            5_000_000);

    private static Contract contract(String customer, List<Line> lines, LocalDate extendedFrom, long discount,
            boolean payAtPickup) {
        return new Contract("RW000123",
                new StoreDto(1L, "RentWear USTH", "18 Hoàng Quốc Việt", "Hà Nội", "0824160205", null, null),
                Instant.parse("2026-12-24T17:30:00Z"), Instant.parse("2026-12-25T10:00:00Z"), customer, "0912345678",
                null, lines, LocalDate.parse("2026-12-24"), LocalDate.parse("2026-12-27"), 4, extendedFrom, 4_800_000,
                discount == 0 ? null : "CHAOBAN", discount, 5_000_000, 9_800_000 - discount, payAtPickup,
                payAtPickup ? null : Instant.parse("2026-12-24T18:00:00Z"), new Terms(50, 100, 90, 3));
    }

    private static List<String> pages(Contract c) throws Exception {
        PdfReader reader = new PdfReader(ContractPdf.render(c));
        PdfTextExtractor text = new PdfTextExtractor(reader);
        List<String> pages = IntStream.rangeClosed(1, reader.getNumberOfPages()).mapToObj(i -> {
            try {
                return text.getTextFromPage(i).replaceAll("\\s+", " ");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        reader.close();
        return pages;
    }

    @Test
    void vietnameseTextReadsBack() throws Exception {
        List<String> pages = pages(contract("Nguyễn Thị Ánh Tuyết", List.of(DRESS), null, 0, false));
        assertThat(pages).hasSize(1);
        assertThat(pages.getFirst()).contains("RentWear USTH", "18 Hoàng Quốc Việt, Hà Nội",
                "HỢP ĐỒNG THUÊ TRANG PHỤC", "RW000123", "Ngày lập: 25/12/2026", // 0h30 giờ VN, theo UTC là 24/12
                "Nguyễn Thị Ánh Tuyết", "Váy cưới đuôi cá ngọc trai", "VC-001-M", "1.200.000đ", "9.800.000đ",
                "Đã thanh toán ngày 25/12/2026", "50% giá thuê", "100% tiền cọc", "90% tiền cọc", "trong 3 ngày",
                "ĐẠI DIỆN BÊN A");
        assertThat(pages.getFirst()).doesNotContain("Giảm giá", "Đã gia hạn", "đã trả)");
    }

    @Test
    void discountExtensionReturnedItem_payAtPickup() throws Exception {
        Line returned = new Line("Áo dài", "FREE", null, "AD-1", true, 100_000, 200_000);
        String text = pages(contract("Lan", List.of(DRESS, returned), LocalDate.parse("2026-12-25"), 100_000, true))
                .getFirst();
        assertThat(text).contains("Ngày trả: 27/12/2026", "Đã gia hạn từ 25/12/2026", "Giảm giá (CHAOBAN): -100.000đ",
                "Thanh toán khi nhận đồ", "AD-1 (đã trả)");
    }

    @Test
    void nameTypedWithSeparateMarks_isComposed() throws Exception {
        String name = "Nguyễn Thị Ánh Tuyết";
        assertThat(pages(contract(Normalizer.normalize(name, Normalizer.Form.NFD), List.of(DRESS), null, 0, false))
                .getFirst()).contains(name);
    }

    @Test
    void manyItems_flowToNextPages_headerRepeats_signatureStays() throws Exception {
        List<Line> lines = IntStream.rangeClosed(1, 60).mapToObj(i -> new Line(
                "Váy dạ hội đính đá cổ yếm hở lưng đuôi dài phiên bản giới hạn dành cho tiệc cưới số " + i, "XXL",
                "Xanh ngọc bích đậm ánh kim", "DH-%03d-XXL-XANH".formatted(i), i % 2 == 0, 10_000_000, 100_000_000))
                .toList();
        List<String> pages = pages(contract("K".repeat(100), lines, null, 0, false));
        assertThat(pages.size()).isGreaterThan(2);
        assertThat(pages.get(1)).contains("Tên Size Màu Mã tem");
        // Mã tem dài được xuống dòng ở dấu gạch ngang
        assertThat(String.join("", pages).replace(" ", "")).contains("DH-001-XXL-XANH", "DH-060-XXL-XANH");
        assertThat(pages.getLast()).contains("ĐẠI DIỆN BÊN A", "BÊN B", "Trang " + pages.size());
    }

    @Test
    void everyFontIsEmbeddedBeVietnamPro() throws Exception {
        PdfReader reader = new PdfReader(ContractPdf.render(contract("Lan", List.of(DRESS), null, 0, false)));
        int files = 0;
        for (int i = 0; i < reader.getXrefSize(); i++) {
            PdfObject o = reader.getPdfObject(i);
            if (o instanceof PdfDictionary d && PdfName.FONT.equals(d.get(PdfName.TYPE))) {
                assertThat(d.get(PdfName.BASEFONT).toString()).contains("BeVietnamPro");
            }
            if (o instanceof PdfDictionary d && d.get(PdfName.FONTFILE2) != null) {
                files++;
            }
        }
        assertThat(files).isEqualTo(2);
    }
}
