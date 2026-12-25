package com.rentwear.sizechart;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.product.ProductSize;
import com.rentwear.sizechart.dto.SizeChartDto;
import com.rentwear.sizechart.dto.SizeChartRequest;
import com.rentwear.sizechart.dto.SizeChartRowDto;

import lombok.RequiredArgsConstructor;

/** Bảng size theo danh mục (contract Iter4 3.11, 6.2). */
@Service
@RequiredArgsConstructor
public class SizeChartService {
    private static final Pattern MEASURE = Pattern.compile("(\\d{2,3})(?:–(\\d{2,3}))?");

    private final SizeChartRepository repository;
    private final CategoryRepository categoryRepository;
    private final AuditService audit;

    /** Danh mục chưa có bảng: rows rỗng. */
    @Transactional(readOnly = true)
    public SizeChartDto get(String slug) {
        Category c = categoryRepository.findBySlug(slug).orElseThrow(SizeChartService::notFound);
        return SizeChartDto.of(c, rows(repository.findByCategoryId(c.getId())));
    }

    @Transactional
    public SizeChartDto replace(Long categoryId, SizeChartRequest req) {
        validate(req.rows());
        Category c = repository.findCategoryWithLock(categoryId).orElseThrow(SizeChartService::notFound);
        List<SizeChartRow> old = repository.findByCategoryId(categoryId);
        String changes = changes(c.getSizeNote(), rows(old), req);
        if (!changes.isEmpty()) {
            // InBatch xóa ngay trong DB: chèn trước khi xóa là dính unique (danh mục, size)
            repository.deleteAllInBatch(old);
            repository.saveAll(req.rows().stream().map(r -> entity(c, r)).toList());
            c.setSizeNote(req.note());
            audit.log(AuditAction.SIZE_CHART_UPDATED, AuditTarget.CATEGORY, categoryId, c.getName(), changes);
        }
        return SizeChartDto.of(c, req.rows());
    }

    private static void validate(List<SizeChartRowDto> rows) {
        Set<ProductSize> seen = EnumSet.noneOf(ProductSize.class);
        for (SizeChartRowDto r : rows) {
            if (r.size() == null) {
                throw invalid("Size không hợp lệ");
            }
            if (!seen.add(r.size())) {
                throw invalid("Size " + r.size() + " bị trùng");
            }
            if (r.measures().findAny().isEmpty()) {
                throw invalid("Mỗi size cần ít nhất một số đo");
            }
            if (!r.measures().allMatch(SizeChartService::isMeasure)) {
                throw invalid("Số đo dạng 84 hoặc 84–87");
            }
        }
    }

    private static boolean isMeasure(String s) {
        Matcher m = MEASURE.matcher(s);
        return m.matches() && (m.group(2) == null || Integer.parseInt(m.group(1)) <= Integer.parseInt(m.group(2)));
    }

    /** "M: ngực 84–87 → ngực 85–88; Lưu ý: ..." cho nhật ký; rỗng khi không đổi gì. */
    private static String changes(String oldNote, List<SizeChartRowDto> old, SizeChartRequest req) {
        StringJoiner s = new StringJoiner("; ");
        for (ProductSize size : ProductSize.values()) {
            String before = describe(old, size);
            String after = describe(req.rows(), size);
            if (!before.equals(after)) {
                s.add(size + ": " + before + " → " + after);
            }
        }
        if (!Objects.equals(oldNote, req.note())) {
            s.add("Lưu ý: " + (oldNote == null ? "trống" : oldNote) + " → " + (req.note() == null ? "trống" : req.note()));
        }
        return s.toString();
    }

    private static String describe(List<SizeChartRowDto> rows, ProductSize size) {
        return rows.stream().filter(r -> r.size() == size).findFirst().map(SizeChartRowDto::describe).orElse("trống");
    }

    private static List<SizeChartRowDto> rows(List<SizeChartRow> rows) {
        return rows.stream().map(SizeChartRowDto::from).toList();
    }

    private static SizeChartRow entity(Category c, SizeChartRowDto r) {
        SizeChartRow row = new SizeChartRow();
        row.setCategory(c);
        row.setSize(r.size());
        row.setHeightCm(r.heightCm());
        row.setWeightKg(r.weightKg());
        row.setBustCm(r.bustCm());
        row.setWaistCm(r.waistCm());
        row.setHipCm(r.hipCm());
        return row;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy danh mục");
    }
}
