package com.rentwear.maintenance;

/** Phiếu đang mở = OPEN hoặc IN_PROGRESS; mỗi bộ đồ chỉ có một phiếu đang mở (unique index ở V21). */
public enum MaintenanceStatus {
    OPEN,
    IN_PROGRESS,
    DONE,
    RETIRED,
    CANCELLED
}
