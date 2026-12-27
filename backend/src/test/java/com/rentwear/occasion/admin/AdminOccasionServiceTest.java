package com.rentwear.occasion.admin;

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
import com.rentwear.common.ApiException;
import com.rentwear.occasion.Occasion;
import com.rentwear.occasion.OccasionRepository;
import com.rentwear.occasion.admin.dto.OccasionRequest;
import com.rentwear.product.ProductRepository;

@SuppressWarnings("unchecked")
class AdminOccasionServiceTest {
    private final OccasionRepository occasionRepository = mock();
    private final ProductRepository productRepository = mock();
    private final AuditService audit = mock();
    private final AdminOccasionService service = new AdminOccasionService(occasionRepository, productRepository, audit);

    private static Occasion occasion(long id, String slug) {
        Occasion o = new Occasion();
        o.setId(id);
        o.setName("Đám cưới");
        o.setSlug(slug);
        o.setSortOrder(1);
        return o;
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
    void list_productCountFromOneGroupByQuery() {
        given(occasionRepository.findAllByOrderBySortOrderAscIdAsc())
                .willReturn(List.of(occasion(1, "dam-cuoi"), occasion(9, "sinh-nhat")));
        given(occasionRepository.countProductsByOccasion()).willReturn(List.<Object[]>of(new Object[] {1L, 31L}));

        assertThat(service.list()).extracting(d -> d.productCount()).containsExactly(31L, 0L);
        verify(productRepository, never()).count(any(Specification.class));
    }

    @Test
    void create_blankSlug_generatedFromName_suffixWhenTaken() {
        given(occasionRepository.existsBySlug(anyString())).willReturn(true, false);
        given(occasionRepository.save(any(Occasion.class))).willAnswer(inv -> inv.getArgument(0));

        var dto = service.create(new OccasionRequest("Sinh nhật", null, "Tiệc sinh nhật, thôi nôi", null));

        assertThat(dto.slug()).isEqualTo("sinh-nhat-2");
        assertThat(dto.sortOrder()).isZero();
        verify(audit).log(AuditAction.OCCASION_CREATED, AuditTarget.OCCASION, null, "Sinh nhật", null);
    }

    @Test
    void update_blankSlug_keepsOld_takenSlug_isSlugExists() {
        given(occasionRepository.findById(1L)).willReturn(Optional.of(occasion(1, "dam-cuoi")));

        assertThat(service.update(1L, new OccasionRequest("Cưới hỏi", " ", null, 1)).slug()).isEqualTo("dam-cuoi");

        given(occasionRepository.existsBySlug("an-hoi")).willReturn(true);
        assertThat(thrown(() -> service.update(1L, new OccasionRequest("Cưới hỏi", "an-hoi", null, 1))).getCode())
                .isEqualTo("SLUG_EXISTS");
        verify(audit).log(AuditAction.OCCASION_UPDATED, AuditTarget.OCCASION, 1L, "Cưới hỏi", "Tên: Đám cưới → Cưới hỏi");
        verifyNoMoreInteractions(audit);
    }

    @Test
    void delete_occasionInUse_isOccasionInUse() {
        given(occasionRepository.findById(1L)).willReturn(Optional.of(occasion(1, "dam-cuoi")));
        given(productRepository.count(any(Specification.class))).willReturn(31L);

        ApiException e = thrown(() -> service.delete(1L));

        assertThat(e.getCode()).isEqualTo("OCCASION_IN_USE");
        assertThat(e.getMessage()).isEqualTo("Dịp này đang gắn với 31 sản phẩm");
        verify(occasionRepository, never()).delete(any());
        verifyNoInteractions(audit);
    }

    @Test
    void delete_unusedOccasion_isLogged() {
        given(occasionRepository.findById(1L)).willReturn(Optional.of(occasion(1, "dam-cuoi")));
        service.delete(1L);
        verify(audit).log(AuditAction.OCCASION_DELETED, AuditTarget.OCCASION, 1L, "Đám cưới", null);
    }

    @Test
    void delete_unknown_isNotFound() {
        assertThat(thrown(() -> service.delete(999L)).getCode()).isEqualTo("NOT_FOUND");
    }
}
