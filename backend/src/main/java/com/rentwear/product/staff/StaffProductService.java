package com.rentwear.product.staff;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditChanges;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.common.PageResponse;
import com.rentwear.common.Slugs;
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
import com.rentwear.product.ProductMediaType;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.product.staff.dto.CreateItemsRequest;
import com.rentwear.product.staff.dto.ItemDto;
import com.rentwear.product.staff.dto.ProductRequest;
import com.rentwear.product.staff.dto.StaffProductDetail;
import com.rentwear.product.staff.dto.StaffProductRow;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.event.OrderEventService;

import lombok.RequiredArgsConstructor;

/** API nhân viên: sản phẩm và bộ đồ (contract mục 4). */
@Service
@RequiredArgsConstructor
public class StaffProductService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;
    // Trùng với đường dẫn /api/products/search của Hiếu nếu sau này có /products/{slug}
    static final String RESERVED_SLUG = "search";
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final ProductRepository productRepository;
    private final ProductItemRepository productItemRepository;
    private final ProductMediaRepository productMediaRepository;
    private final CategoryRepository categoryRepository;
    private final OccasionRepository occasionRepository;
    private final MediaUrls mediaUrls;
    private final InventoryItemRepository inventoryItemRepository;
    private final OrderExpiryService expiry;
    private final MaintenanceService maintenance;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final Clock clock;

    // 4.1
    @Transactional(readOnly = true)
    public PageResponse<StaffProductRow> list(String q, String category, String status, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        List<Specification<Product>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            if (q.trim().length() > MAX_Q) {
                throw ApiException.badRequest("q tối đa " + MAX_Q + " ký tự");
            }
            specs.add(StaffProductSpecs.nameOrSlugContains(q.trim()));
        }
        if (status != null && !status.isBlank()) {
            specs.add(StaffProductSpecs.status(switch (status.trim()) {
                case "ACTIVE" -> ProductStatus.ACTIVE;
                case "HIDDEN" -> ProductStatus.HIDDEN;
                default -> throw ApiException.badRequest("status chỉ nhận ACTIVE hoặc HIDDEN");
            }));
        }
        if (category != null && !category.isBlank()) {
            Category c = categoryRepository.findBySlug(category.trim())
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
            specs.add(StaffProductSpecs.categoryId(c.getId()));
        }

        Page<Product> products = productRepository.findAll(Specification.allOf(specs),
                PageRequest.of(page - 1, limit, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"))));
        if (products.isEmpty()) { // page quá số trang hoặc không khớp: items [] nhưng giữ totalItems
            return PageResponse.of(products.map(p -> (StaffProductRow) null));
        }

        // Cả trang: một truy vấn bộ đồ, một truy vấn ảnh chính, một truy vấn danh mục (như ProductService.getCards)
        List<Long> ids = products.map(Product::getId).getContent();
        Map<Long, List<ProductItem>> items = productItemRepository
                .findByProductIdInAndStatusNot(ids, ProductItemStatus.RETIRED).stream()
                .collect(Collectors.groupingBy(i -> i.getProduct().getId()));
        Map<Long, String> thumbnails = productMediaRepository
                .findByProductIdInAndTypeAndPrimaryTrue(ids, ProductMediaType.IMAGE).stream()
                .collect(Collectors.toMap(m -> m.getProduct().getId(), ProductMedia::getUrl, (a, b) -> a));
        Map<Long, String> categoryNames = categoryRepository
                .findAllById(products.map(p -> p.getCategory().getId()).toSet()).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));

        return PageResponse.of(products.map(p -> {
            List<ProductItem> own = items.getOrDefault(p.getId(), List.of());
            int available = (int) own.stream().filter(i -> i.getStatus() == ProductItemStatus.AVAILABLE).count();
            Long categoryId = p.getCategory().getId();
            return new StaffProductRow(p.getId(), p.getSlug(), p.getName(), categoryId,
                    categoryNames.get(categoryId), p.getPricePerDay(), p.getDepositAmount(), p.getStatus(),
                    mediaUrls.toPublic(thumbnails.get(p.getId())), own.size(), available, p.getRentCount(), p.getUpdatedAt());
        }));
    }

    // 4.2
    @Transactional(readOnly = true)
    public StaffProductDetail get(Long id) {
        return detail(findProduct(id));
    }

    // 4.3
    @Transactional
    public StaffProductDetail create(ProductRequest req) {
        String slug;
        if (req.slug() == null) {
            slug = uniqueSlug(Slugs.slugify(req.name()));
        } else {
            slug = checkSlug(req.slug());
            if (productRepository.exists(StaffProductSpecs.slug(slug))) {
                throw slugExists();
            }
        }
        Product p = new Product();
        p.setSlug(slug);
        apply(p, req);
        Instant now = now();
        p.setRentCount(0);
        p.setCreatedAt(now);
        p.setUpdatedAt(now);
        p = productRepository.save(p);
        audit.log(AuditAction.PRODUCT_CREATED, AuditTarget.PRODUCT, p.getId(), p.getName(),
                "Giá: " + OrderEventService.vnd(p.getPricePerDay())
                        + "; Tiền cọc: " + OrderEventService.vnd(p.getDepositAmount()));
        List<String> stored = saveImages(p, req.imageUrls() == null ? List.of() : req.imageUrls());
        return StaffProductDetail.of(p, stored.stream().map(mediaUrls::toPublic).toList(), List.of());
    }

    // 4.4
    @Transactional
    public StaffProductDetail update(Long id, ProductRequest req) {
        Product p = findProduct(id);
        Map<String, Object> before = describe(p);
        if (req.slug() != null && !req.slug().equals(p.getSlug())) {
            String slug = checkSlug(req.slug());
            // Khác slug cũ nên sản phẩm nào khớp cũng là sản phẩm khác
            if (productRepository.exists(StaffProductSpecs.slug(slug))) {
                throw slugExists();
            }
            p.setSlug(slug);
        }
        apply(p, req);
        p.setUpdatedAt(now());
        Map<String, Object> after = describe(p);
        if (req.imageUrls() != null) {
            before.put("Ảnh", imageUrls(id));
            // Xóa ảnh cũ → flush → thêm mới, để không vướng uq_product_media_primary (contract 8.4)
            productMediaRepository.deleteByProductIdAndType(id, ProductMediaType.IMAGE);
            productMediaRepository.flush();
            after.put("Ảnh", saveImages(p, req.imageUrls()));
        }
        String changes = AuditChanges.between(before, after);
        if (!changes.isEmpty()) {
            audit.log(AuditAction.PRODUCT_UPDATED, AuditTarget.PRODUCT, id, p.getName(), changes);
        }
        return detail(p);
    }

    // 4.5
    @Transactional
    public Map<String, Object> changeStatus(Long id, String status) {
        Product p = findProduct(id);
        ProductStatus target = ProductStatus.valueOf(status);
        if (p.getStatus() != target) {
            audit.log(AuditAction.PRODUCT_STATUS_CHANGED, AuditTarget.PRODUCT, id, p.getName(),
                    "Trạng thái: " + p.getStatus() + " → " + target);
        }
        p.setStatus(target);
        p.setUpdatedAt(now());
        return Map.of("id", p.getId(), "status", p.getStatus());
    }

    // 4.6
    @Transactional
    public List<ItemDto> addItems(Long id, CreateItemsRequest req) {
        Product p = findProduct(id);
        ProductSize size = ProductSize.valueOf(req.size());
        long seq = productItemRepository.countByProductIdAndSize(id, size);
        Instant now = now();
        List<ProductItem> created = new ArrayList<>();
        for (int n = 0; n < req.quantity(); n++) {
            String code;
            do {
                code = String.format("P%03d-%s-%02d", id, size, ++seq);
            } while (productItemRepository.existsByCode(code));
            ProductItem item = new ProductItem();
            item.setProduct(p);
            item.setCode(code);
            item.setSize(size);
            item.setColor(req.color());
            item.setStatus(ProductItemStatus.AVAILABLE);
            item.setCreatedAt(now);
            created.add(item);
        }
        audit.log(AuditAction.PRODUCT_ITEMS_ADDED, AuditTarget.PRODUCT, id, p.getName(),
                "Size " + size + (req.color() == null ? "" : ", màu " + req.color()) + ": "
                        + created.stream().map(ProductItem::getCode).collect(Collectors.joining(", ")));
        return productItemRepository.saveAll(created).stream().map(ItemDto::from).toList();
    }

    // 4.7. Không có @Transactional: expireOverdue() cần kết nối DB riêng, gọi khi đang giữ một kết nối dễ làm cạn pool
    public ItemDto changeItemStatus(Long id, Long itemId, String status) {
        ProductItemStatus target = ProductItemStatus.valueOf(status);
        if (target == ProductItemStatus.RENTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ITEM_STATUS",
                    "Không thể đặt trạng thái Đang thuê bằng tay");
        }
        boolean stopsRenting = target == ProductItemStatus.REPAIR || target == ProductItemStatus.RETIRED;
        if (stopsRenting) {
            expiry.expireOverdue();
        }
        return tx.execute(s -> {
            ProductItem item = productItemRepository.findWithLockById(itemId)
                    .filter(i -> i.getProduct().getId().equals(id))
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ đồ"));
            if (item.getStatus() == ProductItemStatus.RENTED) {
                throw new ApiException(HttpStatus.CONFLICT, "ITEM_RENTED",
                        "Bộ đồ đang được thuê, không đổi trạng thái được");
            }
            if (stopsRenting) {
                List<RentalOrderItem> booked = inventoryItemRepository.findUpcoming(List.of(itemId),
                        LocalDate.now(clock));
                if (!booked.isEmpty()) {
                    RentalOrderItem next = booked.getFirst();
                    throw new ApiException(HttpStatus.CONFLICT, "ITEM_BOOKED", "Bộ đồ đã có đơn "
                            + OrderCodes.format(next.getOrder().getId()) + " từ "
                            + next.getStartDate().format(DAY_MONTH)
                            + ", xử lý đơn đó trước hoặc dùng trang Bảo trì để tự đổi đơn");
                }
            }
            if (item.getStatus() != target) {
                audit.log(AuditAction.PRODUCT_ITEM_STATUS_CHANGED, AuditTarget.ITEM, itemId, item.getCode(),
                        "Trạng thái: " + item.getStatus() + " → " + target);
            }
            item.setStatus(target);
            productItemRepository.save(item);
            maintenance.syncWithItem(item, currentUserId());
            return ItemDto.from(item);
        });
    }

    // shortcut: đọc người đang đăng nhập từ SecurityContext vì StaffProductController ngoài phạm vi H8; khi sửa được
    // controller thì truyền jwt.getSubject() như các API khác
    private static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : Long.valueOf(auth.getName());
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
    }

    private List<String> imageUrls(Long productId) {
        return productMediaRepository
                .findByProductIdAndTypeOrderBySortOrderAscIdAsc(productId, ProductMediaType.IMAGE).stream()
                .map(ProductMedia::getUrl).toList();
    }

    /** Các field ghi vào nhật ký sửa; mô tả để cuối vì có thể dài. */
    private static Map<String, Object> describe(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("Giá", OrderEventService.vnd(p.getPricePerDay()));
        m.put("Tiền cọc", OrderEventService.vnd(p.getDepositAmount()));
        m.put("Trạng thái", p.getStatus());
        m.put("Danh mục", p.getCategory().getName());
        m.put("Dịp", p.getOccasions().isEmpty() ? null : p.getOccasions().stream()
                .sorted(Comparator.comparing(Occasion::getId)).map(Occasion::getName).collect(Collectors.joining(", ")));
        m.put("Tên", p.getName());
        m.put("Slug", p.getSlug());
        m.put("Mô tả", p.getDescription());
        return m;
    }

    private StaffProductDetail detail(Product p) {
        List<String> images = imageUrls(p.getId()).stream().map(mediaUrls::toPublic).toList();
        List<ItemDto> items = productItemRepository.findByProductId(p.getId()).stream()
                .sorted(Comparator.comparing(ProductItem::getSize).thenComparing(ProductItem::getCode))
                .map(ItemDto::from).toList();
        return StaffProductDetail.of(p, images, items);
    }

    /** Phần chung của thêm và sửa: danh mục, dịp, bội số 1.000, các field còn lại. */
    private void apply(Product p, ProductRequest req) {
        Category category = categoryRepository.findById(req.categoryId())
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
        List<Long> occasionIds = req.occasionIds().stream().distinct().toList();
        List<Occasion> occasions = occasionRepository.findAllById(occasionIds);
        if (occasions.size() != occasionIds.size()) {
            throw ApiException.notFound("Không tìm thấy dịp sử dụng");
        }
        if (req.pricePerDay() % 1000 != 0) {
            throw validation("pricePerDay: Giá thuê từ 10.000đ đến 50.000.000đ, làm tròn nghìn");
        }
        if (req.depositAmount() % 1000 != 0) {
            throw validation("depositAmount: Tiền cọc từ 0 đến 200.000.000đ, làm tròn nghìn");
        }
        p.setName(req.name());
        p.setDescription(req.description());
        p.setCategory(category);
        p.setPricePerDay(req.pricePerDay());
        p.setDepositAmount(req.depositAmount());
        p.setStatus(ProductStatus.valueOf(req.status()));
        p.setOccasions(new HashSet<>(occasions));
    }

    /** Lưu link ảnh của chính server dạng "/images/..."; trả lại các link đã lưu. */
    private List<String> saveImages(Product p, List<String> imageUrls) {
        List<String> urls = imageUrls.stream().map(mediaUrls::toStored).toList();
        List<ProductMedia> media = new ArrayList<>();
        for (int i = 0; i < urls.size(); i++) {
            ProductMedia m = new ProductMedia();
            m.setProduct(p);
            m.setType(ProductMediaType.IMAGE);
            m.setUrl(urls.get(i));
            m.setPrimary(i == 0);
            m.setSortOrder(i);
            media.add(m);
        }
        productMediaRepository.saveAll(media);
        return urls;
    }

    private static String checkSlug(String slug) {
        if (!Slugs.isValid(slug) || RESERVED_SLUG.equals(slug)) {
            throw validation("slug: Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang");
        }
        return slug;
    }

    /** base, base-2, base-3... tới khi chưa ai dùng. */
    private String uniqueSlug(String base) {
        String slug = base;
        for (int n = 2; RESERVED_SLUG.equals(slug) || productRepository.exists(StaffProductSpecs.slug(slug)); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    private static ApiException slugExists() {
        return new ApiException(HttpStatus.CONFLICT, "SLUG_EXISTS", "Slug này đã được dùng");
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    // DB lưu tới micro giây; cắt trước để response khớp với lần GET sau
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
