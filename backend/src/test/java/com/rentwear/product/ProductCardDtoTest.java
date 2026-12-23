package com.rentwear.product;

import static com.rentwear.product.ProductSize.FREE;
import static com.rentwear.product.ProductSize.L;
import static com.rentwear.product.ProductSize.M;
import static com.rentwear.product.ProductSize.S;
import static com.rentwear.product.ProductSize.XL;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProductCardDtoTest {
    @Test
    void sizeRange_smallestToLargest() {
        assertThat(ProductCardDto.sizeRange(List.of(M, S, L, M))).isEqualTo("S–L");
        assertThat(ProductCardDto.sizeRange(List.of(XL, M))).isEqualTo("M–XL");
    }

    @Test
    void sizeRange_singleSize() {
        assertThat(ProductCardDto.sizeRange(List.of(M, M))).isEqualTo("M");
    }

    @Test
    void sizeRange_freeSize() {
        assertThat(ProductCardDto.sizeRange(List.of(FREE, FREE))).isEqualTo("Free size");
        assertThat(ProductCardDto.sizeRange(List.of(FREE, S, M))).isEqualTo("S–M");
    }

    @Test
    void sizeRange_noItems() {
        assertThat(ProductCardDto.sizeRange(List.of())).isNull();
    }

    @Test
    void availability_countsItemsInStore() {
        assertThat(card(ProductItemStatus.AVAILABLE, ProductItemStatus.RENTED, ProductItemStatus.AVAILABLE))
                .extracting(ProductCardDto::availableCount, ProductCardDto::availability)
                .containsExactly(2, "Còn 2 bộ");
    }

    @Test
    void availability_noneToday_butBookableLater() {
        for (ProductItemStatus s : List.of(ProductItemStatus.RENTED, ProductItemStatus.CLEANING)) {
            assertThat(card(s, ProductItemStatus.REPAIR))
                    .extracting(ProductCardDto::availableCount, ProductCardDto::availability)
                    .containsExactly(0, "Hết hôm nay · đặt trước được");
        }
    }

    @Test
    void availability_nothingBookable() {
        assertThat(card(ProductItemStatus.REPAIR, ProductItemStatus.RETIRED))
                .extracting(ProductCardDto::availableCount, ProductCardDto::availability)
                .containsExactly(0, "Tạm hết");
        assertThat(card().availability()).isEqualTo("Tạm hết");
    }

    private static ProductCardDto card(ProductItemStatus... statuses) {
        return ProductCardDto.from(new Product(), Arrays.stream(statuses).map(s -> {
            ProductItem i = new ProductItem();
            i.setSize(M);
            i.setStatus(s);
            return i;
        }).toList(), null);
    }
}
