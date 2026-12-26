// Nhãn tiếng Việt và màu (tone → class .status-badge--<tone> trong styles/rental.css), contract mục 4.
// Mọi map cùng dạng { KEY: { label, tone? } }; đọc bằng MAP[key]?.label.

export const ORDER_STATUS = {
  PENDING_PAYMENT: { label: "Chờ thanh toán", tone: "warning" },
  CONFIRMED: { label: "Đã xác nhận", tone: "info" },
  PICKED_UP: { label: "Đang thuê", tone: "primary" },
  RETURNED: { label: "Đã trả đồ", tone: "success" },
  COMPLETED: { label: "Hoàn tất", tone: "success" },
  CANCELLED: { label: "Đã hủy", tone: "danger" },
  EXPIRED: { label: "Hết hạn thanh toán", tone: "neutral" },
};

// Nhãn phụ cạnh trạng thái đơn, chỉ hiện khi isAwaitingPickupPayment(order)
export const PAY_ON_PICKUP = { label: "Trả khi nhận đồ", tone: "warning" };

// Đơn khách chọn trả khi nhận đồ mà cửa hàng chưa thu tiền (payOnPickup vẫn true sau khi đã thu).
// Dùng được với OrderDto, OrderSummaryDto, StaffOrderRow, StaffOrderDetail
export function isAwaitingPickupPayment(order) {
  return order.status === "CONFIRMED" && order.payOnPickup && !order.paidAt;
}

// Người khác vừa thao tác trên đơn này: màn hình đang hiện số liệu cũ, phải tải lại đơn
export function isStaleOrder(err) {
  return err?.code === "INVALID_ORDER_STATUS" || err?.code === "ALREADY_RETURNED";
}

export const ORDER_CHANNEL = {
  ONLINE: { label: "Đặt online" },
  WALK_IN: { label: "Tại quầy" },
};

export const PAYMENT_TYPE = {
  CHARGE: { label: "Thu" },
  REFUND: { label: "Hoàn tiền" },
};

export const PAYMENT_METHOD = {
  PAYOS: { label: "QR PayOS" },
  VNPAY: { label: "VNPay" },
  CASH: { label: "Tiền mặt" },
  BANK_TRANSFER: { label: "Chuyển khoản" },
};

export const PAYMENT_STATUS = {
  PENDING: { label: "Chờ xử lý", tone: "warning" },
  PAID: { label: "Đã thanh toán", tone: "success" },
  CANCELLED: { label: "Đã hủy", tone: "danger" },
  EXPIRED: { label: "Hết hạn", tone: "neutral" },
};

// ---------- Iter3 (contract 4.4, 4.5, 4.7) ----------

export const PAYMENT_PURPOSE = {
  RENTAL: { label: "Tiền thuê + cọc" },
  EXTENSION: { label: "Tiền gia hạn" },
  EXTRA_FEE: { label: "Phí vượt cọc" },
  DEPOSIT_REFUND: { label: "Hoàn cọc" },
  CANCEL_REFUND: { label: "Hoàn tiền hủy" },
  OVERPAY_REFUND: { label: "Hoàn tiền trả thừa" },
};

// Tình trạng bộ đồ lúc trả
export const RETURN_CONDITION = {
  GOOD: { label: "Tốt", tone: "success" },
  DIRTY: { label: "Bẩn nặng", tone: "warning" },
  DAMAGED: { label: "Hư hỏng", tone: "danger" },
  LOST: { label: "Mất", tone: "danger" },
};

// Lịch sử đơn (OrderEventDto.type)
export const ORDER_EVENT = {
  CREATED: { label: "Tạo đơn", tone: "info" },
  PAID: { label: "Đã thanh toán", tone: "success" },
  PAY_ON_PICKUP: { label: "Chọn trả khi nhận đồ", tone: "info" },
  PAYMENT_CONFIRMED: { label: "Nhân viên thu tiền", tone: "success" },
  PICKED_UP: { label: "Giao đồ", tone: "primary" },
  ITEM_SWAPPED: { label: "Đổi bộ", tone: "info" },
  REASSIGN_FAILED: { label: "Chưa đổi được bộ", tone: "danger" },
  ITEM_RETURNED: { label: "Nhận trả đồ", tone: "primary" },
  RETURNED: { label: "Trả đủ đồ", tone: "success" },
  COMPLETED: { label: "Hoàn tất", tone: "success" },
  CANCELLED: { label: "Hủy đơn", tone: "danger" },
  EXPIRED: { label: "Hết hạn thanh toán", tone: "neutral" },
  OVERDUE: { label: "Quá hạn trả", tone: "danger" },
  NO_SHOW: { label: "Không tới nhận", tone: "danger" },
  REFUND_PROCESSED: { label: "Đã hoàn tiền", tone: "success" },
  EXTRA_FEE_COLLECTED: { label: "Đã thu thêm phí", tone: "success" },
  EXTENDED: { label: "Gia hạn", tone: "success" },
  EXTENSION_FAILED: { label: "Gia hạn không thành công", tone: "danger" },
};

export const MAINTENANCE_TYPE = {
  CLEANING: { label: "Giặt", tone: "info" },
  REPAIR: { label: "Sửa", tone: "warning" },
};

export const MAINTENANCE_STATUS = {
  OPEN: { label: "Chờ xử lý", tone: "warning" },
  IN_PROGRESS: { label: "Đang làm", tone: "info" },
  DONE: { label: "Xong", tone: "success" },
  RETIRED: { label: "Ngừng dùng", tone: "danger" },
  CANCELLED: { label: "Đã hủy", tone: "neutral" },
};

export const CUSTOMER_RISK = {
  LOW: { label: "Bình thường", tone: "success" },
  MEDIUM: { label: "Cần lưu ý", tone: "warning" },
  HIGH: { label: "Rủi ro cao", tone: "danger" },
};

export const JOB_LABEL = {
  EXPIRE_PENDING: { label: "Hết hạn thanh toán" },
  MARK_OVERDUE: { label: "Đánh dấu quá hạn" },
  COD_NO_SHOW: { label: "Hủy COD không tới nhận" },
  PAID_NO_SHOW: { label: "Hủy đơn không tới nhận" },
  PRUNE_JOB_RUNS: { label: "Dọn nhật ký" },
  RETURN_REMINDER: { label: "Nhắc trả đồ" },
  SEND_EMAILS: { label: "Gửi email" },
  PRUNE_OLD_DATA: { label: "Dọn dữ liệu cũ" },
};

// ---------- Iter4 (contract 4.2, 4.5) ----------

export const EXTENSION_STATUS = {
  PENDING: { label: "Chờ thanh toán", tone: "warning" },
  APPLIED: { label: "Đã gia hạn", tone: "success" },
  EXPIRED: { label: "Hết hạn thanh toán", tone: "neutral" },
  CANCELLED: { label: "Đã hủy", tone: "neutral" },
  FAILED: { label: "Không gia hạn được", tone: "danger" },
};

// Lịch thử đồ
export const FITTING_STATUS = {
  BOOKED: { label: "Đã đặt", tone: "info" },
  DONE: { label: "Đã thử", tone: "success" },
  NO_SHOW: { label: "Không tới", tone: "danger" },
  CANCELLED: { label: "Đã hủy", tone: "neutral" },
};

// "RW000123" → 123 (backend OrderCodes: "RW" + id đệm đủ 6 số); sai dạng → null
export function orderIdFromCode(code) {
  const id = Number(/^RW(\d{6,})$/.exec(code ?? "")?.[1]);
  return id > 0 ? id : null;
}

// Tab "Đơn thuê của tôi" (contract 7.2). Gửi API: status=tab.statuses.join(","); [] = tất cả
export const CUSTOMER_TABS = [
  { key: "all", label: "Tất cả", statuses: [] },
  { key: "pending", label: "Chờ thanh toán", statuses: ["PENDING_PAYMENT"] },
  { key: "confirmed", label: "Sắp nhận", statuses: ["CONFIRMED"] },
  { key: "renting", label: "Đang thuê", statuses: ["PICKED_UP"] },
  { key: "done", label: "Đã xong", statuses: ["RETURNED", "COMPLETED"] },
  { key: "cancelled", label: "Đã hủy", statuses: ["CANCELLED", "EXPIRED"] },
];

// Giống CUSTOMER_TABS, cùng key, chỉ đổi nhãn "Sắp nhận" → "Đã xác nhận"
export const STAFF_TABS = CUSTOMER_TABS.map((tab) =>
  tab.key === "confirmed" ? { ...tab, label: "Đã xác nhận" } : tab
);

// CartItemDto.problem (contract mục 4). NOT_ENOUGH_ITEMS cần số bộ: dùng cartProblemLabel(item)
export const CART_PROBLEM = {
  PRODUCT_HIDDEN: { label: "Sản phẩm tạm ngừng cho thuê" },
  DATES_EXPIRED: { label: "Ngày thuê không còn hợp lệ, hãy chọn lại" },
  NOT_ENOUGH_ITEMS: { label: "Không đủ bộ trống" },
};

// Nhãn lỗi của một dòng giỏ; null nếu dòng đặt được
export function cartProblemLabel(item) {
  if (!item.problem) return null;
  if (item.problem === "NOT_ENOUGH_ITEMS") return `Chỉ còn ${item.freeCount} bộ trống`;
  return CART_PROBLEM[item.problem]?.label ?? item.problem;
}

export const ROLE_LABEL = {
  CUSTOMER: "Khách hàng",
  STAFF: "Nhân viên",
  ADMIN: "Quản trị",
};

export const ACCOUNT_STATUS = {
  ACTIVE: { label: "Hoạt động", tone: "success" },
  LOCKED: { label: "Đã khóa", tone: "danger" },
};
