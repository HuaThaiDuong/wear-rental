package com.rentwear.rental;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;

import java.text.Collator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Bộ đồ cho thuê được và lịch trống (contract 3.2, SQL ở 13.4). Biến thể = (sản phẩm, size, màu).
 * color truyền vào đã chuẩn hóa (trim, rỗng → null); so màu bằng COALESCE(color, '').
 * Nhận đồ hôm nay thì chỉ tính bộ AVAILABLE (đang có ở cửa hàng); từ ngày mai tính cả CLEANING, RENTED.
 * Không tự mở transaction: chạy trong transaction của service gọi (pickFreeItems trả Entity để gắn vào đơn).
 */
@Service
public class AvailabilityService {

    // Bộ cho thuê được: REPAIR, RETIRED không tính. RENTED/CLEANING vẫn đặt được cho ngày không trùng lịch
    private static final Set<ProductItemStatus> BOOKABLE =
            EnumSet.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING, ProductItemStatus.RENTED);

    // Size theo thứ tự enum (XS → XXL, FREE cuối); cùng size thì màu null trước, rồi theo tên màu tiếng Việt
    private static final Comparator<Variant> VARIANT_ORDER = Comparator.comparing(Variant::size)
            .thenComparing(Variant::color, Comparator.nullsFirst(Collator.getInstance(Locale.forLanguageTag("vi"))));

    // CAST(:color AS varchar) bắt buộc: thiếu nó, color = null làm Postgres báo
    // "could not determine data type of parameter"
    private static final String CALENDAR_SQL = """
            SELECT d::date AS day,
                   (SELECT count(*) FROM product_items i
                    WHERE i.product_id = :productId AND i.size = :size
                      AND COALESCE(i.color, '') = COALESCE(CAST(:color AS varchar), '')
                      AND (i.status = 'AVAILABLE'
                           OR (i.status IN ('CLEANING', 'RENTED') AND d::date <> CAST(:today AS date)))
                      AND NOT EXISTS (SELECT 1 FROM rental_order_items r
                                      WHERE r.product_item_id = i.id AND r.active
                                        AND d::date BETWEEN r.start_date AND r.end_date)) AS free_count
            FROM generate_series(CAST(:from AS date), CAST(:to AS date), interval '1 day') AS d
            """;

    // Ưu tiên AVAILABLE, rồi CLEANING, rồi RENTED; cùng nhóm thì id nhỏ trước
    private static final String PICK_SQL = """
            SELECT i.* FROM product_items i
            WHERE i.product_id = :productId AND i.size = :size
              AND COALESCE(i.color, '') = COALESCE(CAST(:color AS varchar), '')
              AND i.status IN (:statuses)
              AND NOT EXISTS (SELECT 1 FROM rental_order_items r
                              WHERE r.product_item_id = i.id AND r.active
                                AND r.start_date <= :endDate AND r.end_date >= :startDate)
            ORDER BY CASE i.status WHEN 'AVAILABLE' THEN 0 WHEN 'CLEANING' THEN 1 ELSE 2 END, i.id
            LIMIT :quantity
            """;

    // Bộ còn cho thuê được và trống suốt khoảng, không tính các dòng của đơn excludeOrderId (null: không loại đơn nào)
    private static final String ITEM_FREE_SQL = """
            SELECT EXISTS (SELECT 1 FROM product_items i
                           WHERE i.id = :itemId
                             AND i.status IN ('AVAILABLE', 'CLEANING', 'RENTED')
                             AND NOT EXISTS (SELECT 1 FROM rental_order_items r
                                             WHERE r.product_item_id = i.id AND r.active
                                               AND r.start_date <= :endDate AND r.end_date >= :startDate
                                               AND r.order_id IS DISTINCT FROM CAST(:excludeOrderId AS bigint)))
            """;

    private final ProductItemRepository productItemRepository;
    private final RentalDates rentalDates;

    @PersistenceContext
    private EntityManager em;

    public AvailabilityService(ProductItemRepository productItemRepository, RentalDates rentalDates) {
        this.productItemRepository = productItemRepository;
        this.rentalDates = rentalDates;
    }

    /** Các biến thể có ít nhất một bộ cho thuê được, xếp theo contract 5.1. */
    public List<Variant> variants(Long productId) {
        record Key(ProductSize size, String color) {
        }
        Map<Key, Long> counts = bookableItems(productId)
                .collect(groupingBy(i -> new Key(i.getSize(), i.getColor()), counting()));
        return counts.entrySet().stream()
                .map(e -> new Variant(e.getKey().size(), e.getKey().color(), e.getValue().intValue()))
                .sorted(VARIANT_ORDER)
                .toList();
    }

    /** Số bộ cho thuê được của biến thể (0: biến thể không có). */
    public int countBookable(Long productId, ProductSize size, String color) {
        return (int) bookableItems(productId)
                .filter(i -> i.getSize() == size && sameColor(i.getColor(), color))
                .count();
    }

    /** Mỗi ngày trong [from, to]: số bộ cho thuê được mà ngày đó chưa bị giữ lịch. */
    public List<DayFree> calendar(Long productId, ProductSize size, String color, LocalDate from, LocalDate to) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(CALENDAR_SQL)
                .setParameter("productId", productId)
                .setParameter("size", size.name())
                .setParameter("color", color)
                .setParameter("from", from)
                .setParameter("to", to)
                .setParameter("today", rentalDates.today())
                .getResultList();
        return rows.stream()
                .map(r -> new DayFree((LocalDate) r[0], ((Number) r[1]).intValue()))
                .toList();
    }

    /** Số bộ trống suốt cả khoảng [start, end] (không phải theo từng ngày). */
    public int freeCount(Long productId, ProductSize size, String color, LocalDate start, LocalDate end) {
        // Cùng câu SQL với lúc chọn bộ, để "còn N bộ" luôn khớp với số bộ checkout chọn được
        return pickFreeItems(productId, size, color, start, end, Integer.MAX_VALUE).size();
    }

    /** Tối đa quantity bộ trống suốt [start, end]. Trả ít hơn quantity nghĩa là không đủ đồ. */
    public List<ProductItem> pickFreeItems(Long productId, ProductSize size, String color,
            LocalDate start, LocalDate end, int quantity) {
        Set<ProductItemStatus> statuses = start.equals(rentalDates.today())
                ? EnumSet.of(ProductItemStatus.AVAILABLE) : BOOKABLE;
        @SuppressWarnings("unchecked")
        List<ProductItem> items = em.createNativeQuery(PICK_SQL, ProductItem.class)
                .setParameter("productId", productId)
                .setParameter("size", size.name())
                .setParameter("color", color)
                .setParameter("startDate", start)
                .setParameter("endDate", end)
                .setParameter("statuses", statuses.stream().map(Enum::name).toList())
                .setParameter("quantity", quantity)
                .getResultList();
        return items;
    }

    /** Bộ còn cho thuê được và không bị đơn nào khác (ngoài excludeOrderId) giữ lịch trong [start, end]. */
    public boolean isItemFree(Long itemId, LocalDate start, LocalDate end, Long excludeOrderId) {
        return (Boolean) em.createNativeQuery(ITEM_FREE_SQL)
                .setParameter("itemId", itemId)
                .setParameter("startDate", start)
                .setParameter("endDate", end)
                .setParameter("excludeOrderId", excludeOrderId)
                .getSingleResult();
    }

    private Stream<ProductItem> bookableItems(Long productId) {
        return productItemRepository.findByProductId(productId).stream()
                .filter(i -> BOOKABLE.contains(i.getStatus()));
    }

    // Như COALESCE(color, '') trong SQL
    private static boolean sameColor(String a, String b) {
        return Objects.equals(a == null ? "" : a, b == null ? "" : b);
    }
}
