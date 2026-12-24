package com.rentwear.audit;

/** Loại đối tượng của một dòng nhật ký (contract Iter4 6.6). */
public enum AuditTarget {
    ACCOUNT,
    PRODUCT,
    ITEM,
    CATEGORY,
    OCCASION,
    VOUCHER,
    REVIEW,
    REPORT,
    /** Đăng nhập bị khóa tạm: targetLabel là email, có thể không có tài khoản. */
    EMAIL
}
