package com.rentwear.product.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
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

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.inventory.InventoryItemRepository;
import com.rentwear.maintenance.MaintenanceService;
import com.rentwear.occasion.Occasion;
import com.rentwear.occasion.OccasionRepository;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductMedia;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.product.staff.dto.CreateItemsRequest;
import com.rentwear.product.staff.dto.ItemDto;
import com.rentwear.product.staff.dto.ProductRequest;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;

@SuppressWarnings("unchecked")
class StaffProductServiceTest {
    private final ProductRepository productRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final ProductMediaRepository mediaRepository = mock();
    private final CategoryRepository categoryRepository = mock();
    private final OccasionRepository occasionRepository = mock();
    private final InventoryItemRepository inventoryItemRepository = mock();
    private final MaintenanceService maintenance = mock();
    private final AuditService audit = mock();
    private final StaffProductService service = new StaffProductService(
            productRepository, itemRepository, mediaRepository, categoryRepository, occasionRepository,
            new MediaUrls("http://localhost:8080"), inventoryItemRepository, mock(OrderExpiryService.class),
            maintenance, audit, new TransactionTemplate(mock(PlatformTransactionManager.class)),
            Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), TimeConfig.VIETNAM));

    private static ProductRequest request(String slug, long price, List<Long> occasionIds) {
        return new ProductRequest("Áo dài lụa xanh ngọc", slug, null, 3L, price, 600_000L, "HIDDEN",
                occasionIds, List.of("https://img.test/a.jpg"));
    }

    private static Category category() {
        Category c = new Category();
        c.setId(3L);
        c.setName("Áo dài");
        return c;
    }

    private static Occasion occasion(long id) {
        Occasion o = new Occasion();
        o.setId(id);
        o.setName("Dịp " + id);
        return o;
    }

    private static Product product(long id, String slug) {
        Product p = new Product();
        p.setId(id);
        p.setSlug(slug);
        p.setName("Áo dài lụa");
        p.setCategory(category());
        p.setPricePerDay(150_000L);
        p.setDepositAmount(600_000L);
        p.setStatus(ProductStatus.ACTIVE);
        p.setRentCount(5);
        return p;
    }

    private static ProductItem item(ProductItemStatus status) {
        ProductItem i = new ProductItem();
        i.setId(31L);
        i.setProduct(product(51L, "vest"));
        i.setCode("VS-001-DEN-M-01");
        i.setSize(ProductSize.M);
        i.setStatus(status);
        return i;
    }

    private void categoryAndOccasionsExist() {
        given(categoryRepository.findById(3L)).willReturn(Optional.of(category()));
        given(occasionRepository.findAllById(anyList())).willAnswer(inv ->
                ((List<Long>) inv.getArgument(0)).stream().map(StaffProductServiceTest::occasion).toList());
        given(productRepository.save(any(Product.class))).willAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(51L);
            return p;
        });
    }

    private static void assertCode(Runnable call, String code) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo(code);
    }

    @Test
    void create_slugTaken_isSlugExists() {
        given(productRepository.exists(any(Specification.class))).willReturn(true);
        assertCode(() -> service.create(request("ao-dai", 180_000, List.of())), "SLUG_EXISTS");
        verify(productRepository, never()).save(any());
    }

    @Test
    void create_reservedOrInvalidSlug_isValidationError() {
        assertCode(() -> service.create(request("search", 180_000, List.of())), "VALIDATION_ERROR");
        assertCode(() -> service.create(request("Ao-Dai", 180_000, List.of())), "VALIDATION_ERROR");
    }

    @Test
    void create_blankSlug_generatedFromName_suffixWhenTaken() {
        categoryAndOccasionsExist();
        given(productRepository.exists(any(Specification.class))).willReturn(true, false);

        var detail = service.create(request("  ", 180_000, List.of(2L, 3L, 2L)));

        assertThat(detail.slug()).isEqualTo("ao-dai-lua-xanh-ngoc-2");
        assertThat(detail.occasionIds()).containsExactly(2L, 3L);
        assertThat(detail.rentCount()).isZero();
        assertThat(detail.createdAt()).isNotNull().isEqualTo(detail.updatedAt());
        assertThat(detail.items()).isEmpty();
        assertThat(detail.imageUrls()).containsExactly("https://img.test/a.jpg");
        verify(audit).log(AuditAction.PRODUCT_CREATED, AuditTarget.PRODUCT, 51L, "Áo dài lụa xanh ngọc",
                "Giá: 180.000đ; Tiền cọc: 600.000đ");
    }

    @Test
    void create_ownImageUrl_storedRelative_returnedFull() {
        categoryAndOccasionsExist();
        var req = new ProductRequest("Áo dài lụa xanh ngọc", "ao-dai-moi", null, 3L, 180_000L, 600_000L, "HIDDEN",
                List.of(), List.of("http://localhost:8080/images/products/a.webp", "https://img.test/b.jpg"));

        var detail = service.create(req);

        ArgumentCaptor<List<ProductMedia>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(ProductMedia::getUrl)
                .containsExactly("/images/products/a.webp", "https://img.test/b.jpg");
        assertThat(detail.imageUrls())
                .containsExactly("http://localhost:8080/images/products/a.webp", "https://img.test/b.jpg");
    }

    @Test
    void update_blankSlug_keepsOld() {
        categoryAndOccasionsExist();
        given(productRepository.findById(51L)).willReturn(Optional.of(product(51L, "slug-cu")));

        var detail = service.update(51L, request(null, 180_000, List.of()));

        assertThat(detail.slug()).isEqualTo("slug-cu");
        verify(productRepository, never()).exists(any(Specification.class));
        verify(mediaRepository).flush();
    }

    @Test
    void update_withoutImageUrls_keepsImages() {
        categoryAndOccasionsExist();
        given(productRepository.findById(51L)).willReturn(Optional.of(product(51L, "slug-cu")));

        service.update(51L, new ProductRequest("Áo dài", null, null, 3L, 180_000L, 600_000L, "HIDDEN", List.of(), null));

        verify(mediaRepository, never()).deleteByProductIdAndType(any(), any());
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void update_logsOnlyChangedFields_nothingWhenSame() {
        categoryAndOccasionsExist();
        given(productRepository.findById(51L)).willReturn(Optional.of(product(51L, "slug-cu")));
        var req = new ProductRequest("Áo dài lụa", null, null, 3L, 180_000L, 600_000L, "HIDDEN", List.of(2L, 1L),
                List.of("https://img.test/a.jpg"));
        service.update(51L, req);
        verify(audit).log(AuditAction.PRODUCT_UPDATED, AuditTarget.PRODUCT, 51L, "Áo dài lụa",
                "Giá: 150.000đ → 180.000đ; Trạng thái: ACTIVE → HIDDEN; Dịp: trống → Dịp 1, Dịp 2; Ảnh: 0 → 1");

        service.update(51L, new ProductRequest("Áo dài lụa", null, null, 3L, 180_000L, 600_000L, "HIDDEN",
                List.of(1L, 2L), null));
        verifyNoMoreInteractions(audit);
    }

    @Test
    void changeStatus_loggedOnce_sameStatusIsNot() {
        given(productRepository.findById(51L)).willReturn(Optional.of(product(51L, "x")));
        service.changeStatus(51L, "HIDDEN");
        service.changeStatus(51L, "HIDDEN");
        verify(audit).log(AuditAction.PRODUCT_STATUS_CHANGED, AuditTarget.PRODUCT, 51L, "Áo dài lụa",
                "Trạng thái: ACTIVE → HIDDEN");
        verifyNoMoreInteractions(audit);
    }

    @Test
    void unknownOccasion_isNotFound() {
        given(categoryRepository.findById(3L)).willReturn(Optional.of(category()));
        given(productRepository.exists(any(Specification.class))).willReturn(false);
        given(occasionRepository.findAllById(anyList())).willReturn(List.of(occasion(2L)));

        assertThatThrownBy(() -> service.create(request(null, 180_000, List.of(2L, 99L))))
                .isInstanceOf(ApiException.class).hasMessage("Không tìm thấy dịp sử dụng");
    }

    @Test
    void priceNotMultipleOf1000_isValidationError() {
        categoryAndOccasionsExist();
        given(productRepository.exists(any(Specification.class))).willReturn(false);
        assertCode(() -> service.create(request(null, 150_500, List.of())), "VALIDATION_ERROR");
    }

    @Test
    void addItems_codeIsP051_M_02_andSkipsTakenCodes() {
        given(productRepository.findById(51L)).willReturn(Optional.of(product(51L, "x")));
        given(itemRepository.countByProductIdAndSize(51L, ProductSize.M)).willReturn(1L);
        given(itemRepository.existsByCode(anyString())).willAnswer(inv -> inv.getArgument(0).equals("P051-M-03"));
        given(itemRepository.saveAll(anyList())).willAnswer(inv -> inv.getArgument(0));

        List<ItemDto> items = service.addItems(51L, new CreateItemsRequest("M", " Đen ", 2));

        assertThat(items).extracting(ItemDto::code).containsExactly("P051-M-02", "P051-M-04");
        verify(audit).log(AuditAction.PRODUCT_ITEMS_ADDED, AuditTarget.PRODUCT, 51L, "Áo dài lụa",
                "Size M, màu Đen: P051-M-02, P051-M-04");
        assertThat(items).allSatisfy(i -> {
            assertThat(i.status()).isEqualTo(ProductItemStatus.AVAILABLE);
            assertThat(i.color()).isEqualTo("Đen");
        });
    }

    @Test
    void setRented_isInvalidItemStatus() {
        assertCode(() -> service.changeItemStatus(51L, 31L, "RENTED"), "INVALID_ITEM_STATUS");
    }

    @Test
    void itemCurrentlyRented_isItemRented() {
        given(itemRepository.findWithLockById(31L)).willReturn(Optional.of(item(ProductItemStatus.RENTED)));
        assertCode(() -> service.changeItemStatus(51L, 31L, "CLEANING"), "ITEM_RENTED");
        verifyNoInteractions(audit);
    }

    @Test
    void retiredBackToAvailable_isAllowed() {
        given(itemRepository.findWithLockById(31L)).willReturn(Optional.of(item(ProductItemStatus.RETIRED)));
        assertThat(service.changeItemStatus(51L, 31L, "AVAILABLE").status()).isEqualTo(ProductItemStatus.AVAILABLE);
    }

    @Test
    void bookedItem_toRepairOrRetired_isItemBooked_otherStatusAllowed() {
        ProductItem item = item(ProductItemStatus.AVAILABLE);
        given(itemRepository.findWithLockById(31L)).willReturn(Optional.of(item));
        RentalOrder order = new RentalOrder();
        order.setId(123L);
        RentalOrderItem booking = new RentalOrderItem();
        booking.setOrder(order);
        booking.setStartDate(LocalDate.parse("2026-12-20"));
        given(inventoryItemRepository.findUpcoming(List.of(31L), LocalDate.parse("2026-12-16")))
                .willReturn(List.of(booking));

        for (String status : List.of("REPAIR", "RETIRED")) {
            assertThatThrownBy(() -> service.changeItemStatus(51L, 31L, status))
                    .hasFieldOrPropertyWithValue("code", "ITEM_BOOKED")
                    .hasMessage("Bộ đồ đã có đơn RW000123 từ 20/12, xử lý đơn đó trước"
                            + " hoặc dùng trang Bảo trì để tự đổi đơn");
        }
        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.AVAILABLE);
        verify(itemRepository, never()).save(any());
        verify(maintenance, never()).syncWithItem(any(), any());
        verifyNoInteractions(audit);

        assertThat(service.changeItemStatus(51L, 31L, "CLEANING").status()).isEqualTo(ProductItemStatus.CLEANING);
        verify(itemRepository).save(item);
        verify(maintenance).syncWithItem(item, null);
        service.changeItemStatus(51L, 31L, "CLEANING"); // không đổi: không thêm dòng
        verify(audit).log(AuditAction.PRODUCT_ITEM_STATUS_CHANGED, AuditTarget.ITEM, 31L, "VS-001-DEN-M-01",
                "Trạng thái: AVAILABLE → CLEANING");
        verifyNoMoreInteractions(audit);
    }

    @Test
    void itemWithoutUpcomingBooking_canBeRetired() { // lịch đã qua: findUpcoming trả rỗng
        given(itemRepository.findWithLockById(31L)).willReturn(Optional.of(item(ProductItemStatus.AVAILABLE)));
        assertThat(service.changeItemStatus(51L, 31L, "RETIRED").status()).isEqualTo(ProductItemStatus.RETIRED);
    }

    @Test
    void itemOfOtherProduct_isNotFound() {
        given(itemRepository.findWithLockById(31L)).willReturn(Optional.of(item(ProductItemStatus.AVAILABLE)));
        assertCode(() -> service.changeItemStatus(52L, 31L, "CLEANING"), "NOT_FOUND");
    }

    @Test
    void list_badParams_areBadRequest() {
        assertCode(() -> service.list(null, null, null, 0, 20), "BAD_REQUEST");
        assertCode(() -> service.list(null, null, null, 1, 101), "BAD_REQUEST");
        assertCode(() -> service.list(null, null, "DELETED", 1, 20), "BAD_REQUEST");
    }
}
