package com.rentwear.maintenance;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rentwear.product.ProductItemStatus;

/** Truy vấn riêng của trang Bảo trì; không sửa MaintenanceTicketRepository (của Dương). */
interface MaintenanceQueryRepository
        extends Repository<MaintenanceTicket, Long>, JpaSpecificationExecutor<MaintenanceTicket> {

    @Override
    @EntityGraph(attributePaths = {"productItem.product", "sourceOrderItem", "createdBy", "completedBy"})
    Page<MaintenanceTicket> findAll(Specification<MaintenanceTicket> spec, Pageable pageable);

    // Hai câu dưới không nạp entity: nạp trước khi khóa thì Hibernate giữ lại trạng thái cũ
    @Query("select t.productItem.id from MaintenanceTicket t where t.id = :id")
    Optional<Long> findItemId(@Param("id") Long id);

    @Query("select i.status from ProductItem i where i.id = :itemId")
    Optional<ProductItemStatus> findItemStatus(@Param("itemId") Long itemId);

    /** Khách đang giữ bộ này. */
    @Query("select count(r) > 0 from RentalOrderItem r where r.productItem.id = :itemId and r.active = true "
            + "and r.order.status = com.rentwear.rental.RentalOrderStatus.PICKED_UP")
    boolean isPickedUp(@Param("itemId") Long itemId);

    interface TypeCount {
        MaintenanceType getType();

        long getTotal();

        long getOverdue();
    }

    @Query("select t.type as type, count(t) as total, sum(case when t.dueDate <= :today then 1 else 0 end) as overdue "
            + "from MaintenanceTicket t where t.status in :statuses group by t.type")
    List<TypeCount> countByType(@Param("statuses") Collection<MaintenanceStatus> statuses,
            @Param("today") LocalDate today);
}
