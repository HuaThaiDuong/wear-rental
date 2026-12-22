package com.rentwear.maintenance;

import java.util.Collection;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {

    /** Phiếu đang mở của bộ đồ: truyền OPEN, IN_PROGRESS (DB chỉ cho một phiếu mở mỗi bộ). */
    Optional<MaintenanceTicket> findFirstByProductItemIdAndStatusIn(Long productItemId,
            Collection<MaintenanceStatus> statuses);
}
