package com.rentwear.rental.cart.dto;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.rentwear.product.Product;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.cart.CartItem;

/**
 * Một dòng giỏ (contract 4). Tiền tính theo giá hiện tại của sản phẩm.
 * problem: null | PRODUCT_HIDDEN | DATES_EXPIRED | NOT_ENOUGH_ITEMS.
 */
public record CartItemDto(
        Long id,
        Long productId,
        String productSlug,
        String productName,
        String thumbnailUrl,
        ProductSize size,
        String color,
        LocalDate startDate,
        LocalDate endDate,
        int rentalDays,
        int quantity,
        long pricePerDay,
        long depositPerItem,
        long rentalFee,
        long depositAmount,
        long totalAmount,
        int freeCount,
        String problem) {

    public static CartItemDto of(CartItem c, String thumbnailUrl, int freeCount, String problem) {
        Product p = c.getProduct();
        int days = (int) ChronoUnit.DAYS.between(c.getStartDate(), c.getEndDate()) + 1;
        long rentalFee = p.getPricePerDay() * days * c.getQuantity();
        long deposit = p.getDepositAmount() * c.getQuantity();
        return new CartItemDto(c.getId(), p.getId(), p.getSlug(), p.getName(), thumbnailUrl, c.getSize(), c.getColor(),
                c.getStartDate(), c.getEndDate(), days, c.getQuantity(), p.getPricePerDay(), p.getDepositAmount(),
                rentalFee, deposit, rentalFee + deposit, freeCount, problem);
    }
}
