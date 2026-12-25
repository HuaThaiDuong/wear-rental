package com.rentwear.sizechart.dto;

import java.util.Comparator;
import java.util.List;

import com.rentwear.category.Category;

/** Bảng size của danh mục (contract Iter4 6.2), rows xếp XS → XXL, FREE. */
public record SizeChartDto(Long categoryId, String categoryName, String note, List<SizeChartRowDto> rows) {

    public static SizeChartDto of(Category c, List<SizeChartRowDto> rows) {
        return new SizeChartDto(c.getId(), c.getName(), c.getSizeNote(),
                rows.stream().sorted(Comparator.comparing(SizeChartRowDto::size)).toList());
    }
}
