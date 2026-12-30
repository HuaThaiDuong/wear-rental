package com.rentwear.voucher.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.PageResponse;
import com.rentwear.config.TimeConfig;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.user.UserRepository;
import com.rentwear.voucher.Voucher;
import com.rentwear.voucher.VoucherRedemptionRepository;
import com.rentwear.voucher.VoucherRedemptionRepository.Usage;
import com.rentwear.voucher.VoucherRepository;
import com.rentwear.voucher.VoucherType;
import com.rentwear.voucher.dto.VoucherRequest;
import com.rentwear.voucher.dto.VoucherRow;
import com.rentwear.voucher.dto.VoucherState;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;

class AdminVoucherServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-15T23:30:00Z"); // 16/12 giờ VN
    private static final LocalDate TODAY = LocalDate.parse("2026-12-16");

    private final VoucherRepository repository = mock();
    private final VoucherRedemptionRepository redemptions = mock();
    private final OrderExpiryService expiry = mock();
    private final AuditService audit = mock();
    private final PlatformTransactionManager txManager = mock();
    private final AdminVoucherService service = new AdminVoucherService(repository, redemptions,
            mock(UserRepository.class), expiry, audit, new TransactionTemplate(txManager),
            Clock.fixed(NOW, TimeConfig.VIETNAM));
    private Voucher voucher;

    @BeforeEach
    void setUp() {
        voucher = new Voucher();
        voucher.setId(1L);
        voucher.setCode("CHAOBAN");
        voucher.setName("Giảm 10%");
        voucher.setType(VoucherType.PERCENT);
        voucher.setValue(10L);
        voucher.setMaxDiscount(100_000L);
        voucher.setStartDate(LocalDate.parse("2026-12-01"));
        voucher.setEndDate(LocalDate.parse("2026-12-31"));
        given(repository.findWithLockById(1L)).willReturn(Optional.of(voucher));
    }

    private static VoucherRequest request(String code, String type, Long value, Long max, Integer usageLimit) {
        return new VoucherRequest(code, " Giảm 10% ", type, value, max, 0L, usageLimit, 1,
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), true, true);
    }

    private void refused(VoucherRequest req, String message) {
        assertThatThrownBy(() -> service.create(9L, req))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR").hasMessage(message);
    }

    // ---------- Tạo ----------

    @Test
    void create_uppercasesCode_logs() {
        VoucherRow row = service.create(9L, request(" tet2027 ", "FIXED", 50_000L, null, null));

        assertThat(row.code()).isEqualTo("TET2027");
        assertThat(row.name()).isEqualTo("Giảm 10%");
        assertThat(row.state()).isEqualTo(VoucherState.RUNNING);
        assertThat(row.usedCount()).isZero();
        assertThat(row.createdAt()).isEqualTo(NOW);
        verify(audit).log(eq(AuditAction.VOUCHER_CREATED), eq(AuditTarget.VOUCHER), any(), eq("TET2027"),
                contains("Mức giảm: 50.000đ"));
    }

    @Test
    void create_duplicate_exists_alsoWhenTwoRequestsRace() {
        given(repository.existsByCode("CHAOBAN")).willReturn(true);
        assertThatThrownBy(() -> service.create(9L, request("chaoban", "PERCENT", 10L, null, null)))
                .hasFieldOrPropertyWithValue("code", "VOUCHER_EXISTS");

        given(repository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("vouchers_code_key"));
        assertThatThrownBy(() -> service.create(9L, request("MOI", "PERCENT", 10L, null, null)))
                .hasFieldOrPropertyWithValue("code", "VOUCHER_EXISTS");
        verifyNoInteractions(audit);
    }

    @Test
    void create_invalidFields_refused() {
        String code = "Mã gồm 3–20 chữ cái không dấu và số";
        for (String bad : new String[] {null, "  ", "AB", "TẾT2027", "MA-1", "A".repeat(21)}) {
            refused(request(bad, "PERCENT", 10L, null, null), code);
        }
        refused(request("MOI", "PERCENT", 0L, null, null), "Phần trăm từ 1 đến 100");
        refused(request("MOI", "PERCENT", 101L, null, null), "Phần trăm từ 1 đến 100");
        refused(request("MOI", "PERCENT", 10L, 1_500L, null), "Giảm tối đa không hợp lệ");
        refused(request("MOI", "FIXED", 50_000L, 10_000L, null), "Giảm tối đa không hợp lệ");
        for (long bad : new long[] {500, 1_500, 10_001_000}) {
            refused(request("MOI", "FIXED", bad, null, null),
                    "Số tiền giảm từ 1.000đ đến 10.000.000đ, làm tròn nghìn");
        }
        refused(new VoucherRequest("MOI", "Tên mã", "PERCENT", 10L, null, 0L, null, 1, TODAY, TODAY.minusDays(1),
                true, true), "Khoảng ngày không hợp lệ");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void request_beanValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(request("MOI", "PERCENT", 10L, null, null))).isEmpty();
            Set<ConstraintViolation<VoucherRequest>> errors = validator.validate(new VoucherRequest("MOI", " ab ",
                    "KHAC", null, null, 100_000_001L, 0, 101, null, null, null, null));
            assertThat(errors).extracting(e -> e.getPropertyPath().toString()).containsExactlyInAnyOrder("name", "type",
                    "value", "minRentalFee", "usageLimit", "perUserLimit", "startDate", "endDate", "isPublic", "active");
        }
    }

    // ---------- Sửa ----------

    @Test
    void update_ignoresCode_logsOnlyChangedFields() {
        given(redemptions.usages(List.of(1L))).willReturn(List.of(new Usage(1L, 3, 240_000)));

        VoucherRow row = service.update(1L, request("KHAC!", "PERCENT", 20L, 100_000L, 3));

        assertThat(row.code()).isEqualTo("CHAOBAN");
        assertThat(row.usedCount()).isEqualTo(3);
        assertThat(row.totalDiscount()).isEqualTo(240_000);
        assertThat(row.state()).isEqualTo(VoucherState.USED_UP);
        verify(audit).log(AuditAction.VOUCHER_UPDATED, AuditTarget.VOUCHER, 1L, "CHAOBAN",
                "Mức giảm: 10% → 20%; Số lượt: không giới hạn → 3");
        InOrder order = inOrder(expiry, txManager, repository, redemptions);
        order.verify(expiry).expireOverdue();
        order.verify(txManager).getTransaction(any());
        order.verify(repository).findWithLockById(1L);
        order.verify(redemptions).usages(List.of(1L));
    }

    @Test
    void update_nothingChanged_noLog() {
        service.update(1L, request(null, "PERCENT", 10L, 100_000L, null));

        assertThat(voucher.getUpdatedAt()).isNull();
        verifyNoInteractions(audit);
    }

    @Test
    void update_limitBelowUsed_refused() {
        given(redemptions.usages(List.of(1L))).willReturn(List.of(new Usage(1L, 3, 240_000)));

        assertThatThrownBy(() -> service.update(1L, request(null, "PERCENT", 10L, 100_000L, 2)))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR")
                .hasMessage("Mã đã dùng 3 lượt, giới hạn không được nhỏ hơn");
        assertThat(voucher.getUsageLimit()).isNull();
        verifyNoInteractions(audit);
    }

    // ---------- Bật/tắt, xóa ----------

    @Test
    void setActive_logsOnlyRealChange() {
        assertThat(service.setActive(1L, false).state()).isEqualTo(VoucherState.PAUSED);
        service.setActive(1L, false);

        verify(audit).log(AuditAction.VOUCHER_TOGGLED, AuditTarget.VOUCHER, 1L, "CHAOBAN", "đang bật → đã tắt");
        verifyNoMoreInteractions(audit);
    }

    @Test
    void delete_everUsed_refused_unused_deletedAndLogged() {
        given(redemptions.existsByVoucherId(1L)).willReturn(true);
        assertThatThrownBy(() -> service.delete(1L))
                .hasFieldOrPropertyWithValue("code", "VOUCHER_USED")
                .hasMessage("Mã đã có đơn dùng, chỉ tắt được");
        verify(repository, never()).delete(any(Voucher.class));
        verifyNoInteractions(audit);

        given(redemptions.existsByVoucherId(1L)).willReturn(false);
        service.delete(1L);
        verify(repository).delete(voucher);
        verify(audit).log(AuditAction.VOUCHER_DELETED, AuditTarget.VOUCHER, 1L, "CHAOBAN", "Giảm 10%");
    }

    @Test
    void unknownId_notFound() {
        assertThatThrownBy(() -> service.delete(99L)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThatThrownBy(() -> service.setActive(99L, true)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    // ---------- Danh sách ----------

    @Test
    void list_expiresBeforeTransaction_oneUsageQuery() {
        PageRequest page = PageRequest.of(1, 20, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        given(repository.findAll(ArgumentMatchers.<Specification<Voucher>>any(), eq(page))).willReturn(
                new PageImpl<>(List.of(voucher), page, 21));
        given(redemptions.usages(List.of(1L))).willReturn(List.of(new Usage(1L, 3, 240_000)));

        PageResponse<VoucherRow> result = service.list(" 50% ", VoucherState.RUNNING, 2, 20);

        assertThat(result.totalItems()).isEqualTo(21);
        assertThat(result.items()).singleElement().satisfies(r -> {
            assertThat(r.usedCount()).isEqualTo(3);
            assertThat(r.totalDiscount()).isEqualTo(240_000);
        });
        InOrder order = inOrder(expiry, txManager);
        order.verify(expiry).expireOverdue();
        order.verify(txManager).getTransaction(any());
    }

    @Test
    void state_priority() {
        voucher.setUsageLimit(1);
        voucher.setActive(false);
        voucher.setStartDate(TODAY.plusDays(1));
        assertThat(VoucherState.of(voucher, 1, TODAY)).isEqualTo(VoucherState.PAUSED);
        voucher.setActive(true);
        assertThat(VoucherState.of(voucher, 1, TODAY)).isEqualTo(VoucherState.UPCOMING);
        voucher.setStartDate(TODAY.minusDays(2));
        voucher.setEndDate(TODAY.minusDays(1));
        assertThat(VoucherState.of(voucher, 1, TODAY)).isEqualTo(VoucherState.EXPIRED);
        voucher.setEndDate(TODAY);
        assertThat(VoucherState.of(voucher, 1, TODAY)).isEqualTo(VoucherState.USED_UP);
        assertThat(VoucherState.of(voucher, 0, TODAY)).isEqualTo(VoucherState.RUNNING);
    }
}
