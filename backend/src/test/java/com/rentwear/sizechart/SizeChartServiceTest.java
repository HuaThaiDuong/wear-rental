package com.rentwear.sizechart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.product.ProductSize;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.sizechart.dto.SizeChartRequest;
import com.rentwear.sizechart.dto.SizeChartRowDto;

@WebMvcTest(value = {SizeChartController.class, AdminSizeChartController.class},
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class SizeChartServiceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private SizeChartService mockService;

    private final SizeChartRepository repository = mock();
    private final CategoryRepository categoryRepository = mock();
    private final AuditService audit = mock();
    private final SizeChartService service = new SizeChartService(repository, categoryRepository, audit);
    private final Category category = new Category();
    private final SizeChartRow oldM = new SizeChartRow();

    @BeforeEach
    void setUp() {
        category.setId(2L);
        category.setName("Vest & suit");
        category.setSizeNote("Chọn theo vai");
        oldM.setSize(ProductSize.M);
        oldM.setBustCm("84–87");
        given(repository.findCategoryWithLock(2L)).willReturn(Optional.of(category));
        given(repository.findByCategoryId(2L)).willReturn(List.of(oldM));
    }

    private static SizeChartRowDto bust(ProductSize size, String bust) {
        return new SizeChartRowDto(size, null, null, bust, null, null);
    }

    private static SizeChartRequest request(SizeChartRowDto... rows) {
        return new SizeChartRequest("Chọn theo vai", List.of(rows));
    }

    @Test
    void replace_deletesBeforeInsert_normalizes_sorts_logsOnlyChanges() {
        var result = service.replace(2L, request(bust(ProductSize.FREE, "100"), bust(ProductSize.M, " 85 - 88\u00a0"),
                bust(ProductSize.XS, "76–79")));

        assertThat(result.rows()).extracting(SizeChartRowDto::size)
                .containsExactly(ProductSize.XS, ProductSize.M, ProductSize.FREE);
        assertThat(result.rows().get(1).bustCm()).isEqualTo("85–88");
        var steps = inOrder(repository);
        steps.verify(repository).findCategoryWithLock(2L);
        steps.verify(repository).deleteAllInBatch(List.of(oldM));
        steps.verify(repository).saveAll(any());
        verify(audit).log(AuditAction.SIZE_CHART_UPDATED, AuditTarget.CATEGORY, 2L, "Vest & suit",
                "XS: trống → ngực 76–79; M: ngực 84–87 → ngực 85–88; FREE: trống → ngực 100");
    }

    @Test
    void replace_sameContent_writesNothing() {
        service.replace(2L, request(bust(ProductSize.M, "84-87")));
        verify(repository, never()).deleteAllInBatch(any());
        verifyNoInteractions(audit);
    }

    @Test
    void replace_onlyNote_isAllowed() {
        assertThat(service.replace(2L, new SizeChartRequest("  Free size ", List.of())).rows()).isEmpty();
        assertThat(category.getSizeNote()).isEqualTo("Free size");
    }

    private void assertInvalid(String message, SizeChartRowDto... rows) {
        assertThatThrownBy(() -> service.replace(2L, request(rows))).isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR").hasMessage(message);
        verifyNoInteractions(repository, audit);
    }

    @ParameterizedTest
    @ValueSource(strings = {"8", "1000", "87–84", "84–", "–84", "84–87–90", "84cm", "84.5", "٨٤"})
    void badMeasure_isRejected(String value) {
        assertInvalid("Số đo dạng 84 hoặc 84–87", bust(ProductSize.M, value));
    }

    @Test
    void badRows_areRejected() {
        assertInvalid("Mỗi size cần ít nhất một số đo", bust(ProductSize.M, "  "));
        assertInvalid("Size M bị trùng", bust(ProductSize.M, "84"), bust(ProductSize.M, "85"));
        assertInvalid("Size không hợp lệ", bust(null, "84"));
    }

    @Test
    void unknownCategory_isNotFound() {
        assertThatThrownBy(() -> service.replace(9L, request())).extracting("code").isEqualTo("NOT_FOUND");
        assertThatThrownBy(() -> service.get("x")).extracting("code").isEqualTo("NOT_FOUND");
    }

    @Test
    void controllers_publicGet_adminPut_missingRowsIs400() throws Exception {
        mockMvc.perform(get("/api/categories/ao-dai/size-chart")).andExpect(status().isOk());
        String path = "/api/admin/categories/2/size-chart";
        var staff = jwt().authorities(new SimpleGrantedAuthority("ROLE_STAFF"));
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        String ok = "{\"note\":null,\"rows\":[]}";
        mockMvc.perform(put(path).with(staff).contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(status().isOk());
        mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"a\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("rows: Vui lòng nhập bảng size"));
    }
}
