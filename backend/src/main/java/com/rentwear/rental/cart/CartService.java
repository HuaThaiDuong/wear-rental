package com.rentwear.rental.cart;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.product.Product;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.cart.dto.AddCartItemRequest;
import com.rentwear.rental.cart.dto.CartDto;
import com.rentwear.rental.cart.dto.CartItemDto;
import com.rentwear.rental.order.OrderMapper;

import lombok.RequiredArgsConstructor;

/**
 * Giỏ thuê (contract 6). Giỏ không giữ đồ, chỉ kiểm tra còn đồ lúc thêm/sửa; đồ được giữ khi checkout.
 * Mọi API gọi expireOverdue() trước để số bộ trống tính đúng.
 */
@Service
@RequiredArgsConstructor
public class CartService {
    static final int MAX_LINES = 20;
    static final int MAX_QUANTITY = 5;
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;
    private final OrderExpiryService expiry;
    private final OrderMapper mapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CartDto get(Long userId) {
        expiry.expireOverdue();
        return view(userId);
    }

    /** Giỏ hiện tại; mỗi dòng kèm số bộ trống và lỗi nếu có. Không gọi expireOverdue (người gọi lo). */
    public CartDto view(Long userId) {
        List<CartItem> lines = cartItemRepository.findByUserIdOrderByStartDateAscEndDateAscIdAsc(userId);
        Map<Long, String> thumbs = mapper.thumbnails(lines.stream().map(l -> l.getProduct().getId()).distinct().toList());
        List<CartItemDto> items = lines.stream().map(l -> {
            int free = freeCount(l);
            return CartItemDto.of(l, thumbs.get(l.getProduct().getId()), free, problem(l, free));
        }).toList();
        return new CartDto(items, items.size());
    }

    @Transactional
    public CartItemDto add(Long userId, AddCartItemRequest req) {
        expiry.expireOverdue();
        return addLine(userId, req.productId(), ProductSize.valueOf(req.size()), req.color(),
                req.startDate(), req.endDate(), req.quantity());
    }

    /**
     * Luật POST /api/me/cart: trùng sản phẩm + size + màu + ngày thì cộng vào dòng cũ.
     * Không có @Transactional và không gọi expireOverdue: reorder gọi hàm này trong transaction của nó,
     * ApiException ném ra không làm hỏng transaction đó. Kiểm hết rồi mới sửa Entity, lỗi thì giỏ không đổi.
     */
    public CartItemDto addLine(Long userId, Long productId, ProductSize size, String color,
            LocalDate start, LocalDate end, int quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
        requireActive(product);
        if (availability.countBookable(productId, size, color) == 0) {
            throw ApiException.notFound("Không có bộ size " + size + (color == null ? "" : " màu " + color));
        }
        rentalDates.validate(start, end);

        List<CartItem> lines = cartItemRepository.findByUserIdOrderByStartDateAscEndDateAscIdAsc(userId);
        CartItem line = lines.stream()
                .filter(l -> l.getProduct().getId().equals(productId) && l.getSize() == size
                        && Objects.equals(l.getColor(), color)
                        && l.getStartDate().equals(start) && l.getEndDate().equals(end))
                .findFirst().orElse(null);
        int total = quantity + (line == null ? 0 : line.getQuantity());
        if (total > MAX_QUANTITY) {
            throw new ApiException(HttpStatus.CONFLICT, "CART_LIMIT", "Mỗi món tối đa " + MAX_QUANTITY + " bộ");
        }
        if (line == null && lines.size() >= MAX_LINES) {
            throw new ApiException(HttpStatus.CONFLICT, "CART_FULL", "Giỏ thuê tối đa " + MAX_LINES + " món");
        }
        int free = requireFree(productId, size, color, start, end, total);

        Instant now = Instant.now(clock);
        if (line == null) {
            line = new CartItem();
            line.setUserId(userId);
            line.setProduct(product);
            line.setSize(size);
            line.setColor(color);
            line.setStartDate(start);
            line.setEndDate(end);
            line.setCreatedAt(now);
        }
        line.setQuantity(total);
        line.setUpdatedAt(now);
        try {
            // id IDENTITY: dòng mới được INSERT ngay trong save(), lỗi unique nổ ra ở đây
            line = cartItemRepository.save(line);
        } catch (DataIntegrityViolationException e) {
            // Hai request (bấm đúp) cùng thêm một dòng mới: request sau dính uq_cart_items_line
            if (String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage()).contains("uq_cart_items_line")) {
                throw new ApiException(HttpStatus.CONFLICT, "CART_CONFLICT",
                        "Món này vừa được thêm vào giỏ, vui lòng tải lại giỏ");
            }
            throw e;
        }
        return toDto(line, free);
    }

    @Transactional
    public CartItemDto update(Long userId, Long id, int quantity) {
        expiry.expireOverdue();
        CartItem line = find(userId, id);
        requireActive(line.getProduct());
        rentalDates.validate(line.getStartDate(), line.getEndDate());
        int free = requireFree(line.getProduct().getId(), line.getSize(), line.getColor(),
                line.getStartDate(), line.getEndDate(), quantity);
        line.setQuantity(quantity);
        line.setUpdatedAt(Instant.now(clock));
        return toDto(line, free);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        expiry.expireOverdue();
        cartItemRepository.delete(find(userId, id));
    }

    private CartItem find(Long userId, Long id) {
        return cartItemRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy món trong giỏ"));
    }

    private CartItemDto toDto(CartItem line, int free) {
        Long productId = line.getProduct().getId();
        return CartItemDto.of(line, mapper.thumbnails(List.of(productId)).get(productId), free, null);
    }

    private int freeCount(CartItem l) {
        return availability.freeCount(l.getProduct().getId(), l.getSize(), l.getColor(), l.getStartDate(), l.getEndDate());
    }

    private String problem(CartItem l, int free) {
        if (l.getProduct().getStatus() != ProductStatus.ACTIVE) {
            return "PRODUCT_HIDDEN";
        }
        try {
            rentalDates.validate(l.getStartDate(), l.getEndDate());
        } catch (ApiException e) {
            return "DATES_EXPIRED";
        }
        return free < l.getQuantity() ? "NOT_ENOUGH_ITEMS" : null;
    }

    private int requireFree(Long productId, ProductSize size, String color, LocalDate start, LocalDate end, int quantity) {
        int free = availability.freeCount(productId, size, color, start, end);
        if (free < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE", "Chỉ còn " + free + " bộ trống từ "
                    + start.format(DAY_MONTH) + " đến " + end.format(DAY_MONTH));
        }
        return free;
    }

    private static void requireActive(Product product) {
        if (product.getStatus() != ProductStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE", "Sản phẩm tạm ngừng cho thuê");
        }
    }
}
