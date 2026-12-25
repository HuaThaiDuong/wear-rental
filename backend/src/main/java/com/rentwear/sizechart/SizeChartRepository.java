package com.rentwear.sizechart;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentwear.category.Category;

import jakarta.persistence.LockModeType;

public interface SizeChartRepository extends JpaRepository<SizeChartRow, Long> {

    List<SizeChartRow> findByCategoryId(Long categoryId);

    /** Hai admin cùng lưu một bảng: người sau chờ người trước, không đụng nhau ở unique (danh mục, size). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.id = :id")
    Optional<Category> findCategoryWithLock(@Param("id") Long id);
}
