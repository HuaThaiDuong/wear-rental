// Nhãn của nhật ký thao tác (contract Iter4 3.13, 6.6)
export const AUDIT_ACTION = {
  LOGIN_SUCCESS: "Đăng nhập",
  LOGIN_LOCKED: "Khóa tạm đăng nhập",
  PASSWORD_CHANGED: "Đổi mật khẩu",
  PASSWORD_RESET: "Đặt lại mật khẩu qua email",
  ACCOUNT_CREATED: "Tạo tài khoản",
  ACCOUNT_ROLE_CHANGED: "Đổi vai trò",
  ACCOUNT_LOCKED: "Khóa tài khoản",
  ACCOUNT_UNLOCKED: "Mở khóa tài khoản",
  ACCOUNT_PASSWORD_ISSUED: "Cấp mật khẩu tạm",
  PRODUCT_CREATED: "Thêm sản phẩm",
  PRODUCT_UPDATED: "Sửa sản phẩm",
  PRODUCT_STATUS_CHANGED: "Đổi trạng thái sản phẩm",
  PRODUCT_ITEMS_ADDED: "Thêm bộ đồ",
  PRODUCT_ITEM_STATUS_CHANGED: "Đổi trạng thái bộ đồ",
  PRODUCT_MEDIA_CHANGED: "Sửa ảnh, video",
  CATEGORY_CREATED: "Thêm danh mục",
  CATEGORY_UPDATED: "Sửa danh mục",
  CATEGORY_DELETED: "Xóa danh mục",
  OCCASION_CREATED: "Thêm dịp",
  OCCASION_UPDATED: "Sửa dịp",
  OCCASION_DELETED: "Xóa dịp",
  SIZE_CHART_UPDATED: "Sửa bảng size",
  VOUCHER_CREATED: "Thêm mã giảm giá",
  VOUCHER_UPDATED: "Sửa mã giảm giá",
  VOUCHER_TOGGLED: "Bật/tắt mã giảm giá",
  VOUCHER_DELETED: "Xóa mã giảm giá",
  REPORT_EXPORTED: "Tải báo cáo",
  REVIEW_HIDDEN: "Ẩn đánh giá",
  REVIEW_SHOWN: "Hiện lại đánh giá",
};

export const AUDIT_TARGET = {
  ACCOUNT: "Tài khoản",
  PRODUCT: "Sản phẩm",
  ITEM: "Bộ đồ",
  CATEGORY: "Danh mục",
  OCCASION: "Dịp",
  VOUCHER: "Mã giảm giá",
  REVIEW: "Đánh giá",
  REPORT: "Báo cáo",
  EMAIL: "Email",
};

const startingWith = (...prefixes) =>
  Object.keys(AUDIT_ACTION).filter((action) => prefixes.some((p) => action.startsWith(p)));

// Nhóm trong bộ lọc → các action gửi lên API
export const AUDIT_GROUPS = {
  account: { label: "Tài khoản", actions: startingWith("ACCOUNT_", "PASSWORD_") },
  login: { label: "Đăng nhập", actions: startingWith("LOGIN_") },
  product: { label: "Sản phẩm", actions: startingWith("PRODUCT_") },
  catalog: { label: "Danh mục & dịp", actions: startingWith("CATEGORY_", "OCCASION_", "SIZE_CHART_") },
  voucher: { label: "Mã giảm giá", actions: startingWith("VOUCHER_") },
  other: { label: "Khác", actions: startingWith("REPORT_", "REVIEW_") },
};
