package com.rentwear.category.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.category.admin.dto.CategoryRequest;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.product.ProductRepository;

@SuppressWarnings("unchecked")
class AdminCategoryServiceTest {
    private final CategoryRepository categoryRepository = mock();
    private final ProductRepository productRepository = mock();
    private final AuditService audit = mock();
    private final AdminCategoryService service = new AdminCategoryService(categoryRepository, productRepository,
            new MediaUrls("http://localhost:8080"), audit);

    private static CategoryRequest request(String name, String slug) {
        return new CategoryRequest(name, slug, "Couple · Gia đình", null, null);
    }

    private static Category category(long id, String slug) {
        Category c = new Category();
        c.setId(id);
        c.setName("Áo dài");
        c.setSlug(slug);
        c.setSortOrder(3);
        return c;
    }

    private void saveAssignsId() {
        given(categoryRepository.save(any(Category.class))).willAnswer(inv -> {
            Category c = inv.getArgument(0);
            c.setId(9L);
            return c;
        });
    }

    private static ApiException thrown(Runnable call) {
        try {
            call.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("Không ném ApiException");
    }

    @Test
    void list_productCountFromOneGroupByQuery_zeroWhenMissing() {
        given(categoryRepository.findAllByOrderBySortOrderAscIdAsc())
                .willReturn(List.of(category(2, "vest-suit"), category(9, "do-doi")));
        given(categoryRepository.countProductsByCategory()).willReturn(List.<Object[]>of(new Object[] {2L, 9L}));

        var list = service.list();

        assertThat(list).extracting(d -> d.productCount()).containsExactly(9L, 0L);
        verify(productRepository, never()).count(any(Specification.class));
    }

    @Test
    void create_blankSlug_generatedFromName_suffixWhenTaken_sortOrderDefaultsTo0() {
        saveAssignsId();
        given(categoryRepository.existsBySlug(anyString())).willReturn(true, false);

        var dto = service.create(request("Đồ đôi", ""));

        assertThat(dto.slug()).isEqualTo("do-doi-2");
        assertThat(dto.sortOrder()).isZero();
        verify(audit).log(AuditAction.CATEGORY_CREATED, AuditTarget.CATEGORY, 9L, "Đồ đôi", null);
        assertThat(dto.productCount()).isZero();
    }

    @Test
    void create_generatedSlugTaken_staysWithin80Chars() {
        saveAssignsId();
        given(categoryRepository.existsBySlug(anyString())).willReturn(true, false);
        // Tên 80 ký tự → slug 80 ký tự "aaa...a-bc"; thêm "-2" phải cắt base còn 78 rồi bỏ "-" cuối
        var dto = service.create(request("a".repeat(77) + " bc", null));

        assertThat(dto.slug()).isEqualTo("a".repeat(77) + "-2");
    }

    @Test
    void create_slugTaken_isSlugExists() {
        given(categoryRepository.existsBySlug("ao-dai")).willReturn(true);

        assertThat(thrown(() -> service.create(request("Áo dài mới", "ao-dai"))).getCode()).isEqualTo("SLUG_EXISTS");
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void update_blankSlug_keepsOld() {
        given(categoryRepository.findById(3L)).willReturn(Optional.of(category(3, "ao-dai")));
        given(productRepository.count(any(Specification.class))).willReturn(12L);

        var dto = service.update(3L, request("Áo dài truyền thống", null));

        assertThat(dto.slug()).isEqualTo("ao-dai");
        assertThat(dto.name()).isEqualTo("Áo dài truyền thống");
        assertThat(dto.productCount()).isEqualTo(12L);
        verify(categoryRepository, never()).existsBySlug(anyString());
        service.update(3L, request("Áo dài truyền thống", null)); // không đổi gì nữa: không thêm dòng
        verify(audit).log(AuditAction.CATEGORY_UPDATED, AuditTarget.CATEGORY, 3L, "Áo dài truyền thống",
                "Tên: Áo dài → Áo dài truyền thống; Thứ tự: 3 → 0; Mô tả: trống → Couple · Gia đình");
        verifyNoMoreInteractions(audit);
    }

    @Test
    void update_newSlugTakenByOther_isSlugExists() {
        given(categoryRepository.findById(3L)).willReturn(Optional.of(category(3, "ao-dai")));
        given(categoryRepository.existsBySlug("vest-suit")).willReturn(true);

        assertThat(thrown(() -> service.update(3L, request("Áo dài", "vest-suit"))).getCode())
                .isEqualTo("SLUG_EXISTS");
    }

    @Test
    void delete_categoryWithProducts_isCategoryInUse() {
        given(categoryRepository.findById(2L)).willReturn(Optional.of(category(2, "vest-suit")));
        given(productRepository.count(any(Specification.class))).willReturn(9L);

        ApiException e = thrown(() -> service.delete(2L));

        assertThat(e.getCode()).isEqualTo("CATEGORY_IN_USE");
        assertThat(e.getMessage()).isEqualTo("Danh mục còn 9 sản phẩm, hãy chuyển sản phẩm sang danh mục khác trước");
        verify(categoryRepository, never()).delete(any());
        verifyNoInteractions(audit);
    }

    @Test
    void delete_emptyCategory_deletes_unknown_isNotFound() {
        Category c = category(9, "do-doi");
        given(categoryRepository.findById(9L)).willReturn(Optional.of(c));

        service.delete(9L);

        verify(categoryRepository).delete(c);
        verify(audit).log(AuditAction.CATEGORY_DELETED, AuditTarget.CATEGORY, 9L, "Áo dài", null);
        assertThat(thrown(() -> service.delete(999L)).getCode()).isEqualTo("NOT_FOUND");
    }
}
